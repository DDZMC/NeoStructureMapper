package com.neostructuremapper.data;

import com.google.gson.JsonParser;
import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.network.payload.SyncSelectionsPayload;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

public final class SelectionStorage {
    private static final DateTimeFormatter BACKUP_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private static final Map<String, SelectionDatabase> DATABASES = new HashMap<>();

    private SelectionStorage() {
    }

    public static SelectionDatabase database(ServerLevel level) {
        String key = storageKey(level);
        return DATABASES.computeIfAbsent(key, ignored -> load(level));
    }

    public static void clearCache() {
        DATABASES.clear();
    }

    public static MainSelection addMainSelection(ServerLevel level, ServerPlayer player, SelectionBounds bounds) {
        SelectionDatabase database = database(level);
        MainSelection selection = database.add(dimensionKey(level), bounds);
        refreshBlocks(level, selection);
        save(level);
        syncAll(level);
        player.displayClientMessage(Component.translatable("message.neostructuremapper.main_created", String.valueOf(selection.id), String.valueOf(selection.blocks.size())), true);
        return selection;
    }

    public static boolean deleteMainSelectionAt(ServerLevel level, ServerPlayer player, BlockPos pos) {
        SelectionDatabase database = database(level);
        boolean removed = database.removeContaining(pos);
        if (removed) {
            save(level);
            syncAll(level);
            player.displayClientMessage(Component.translatable("message.neostructuremapper.main_deleted"), true);
        }
        return removed;
    }

    public static void saveAndSync(ServerLevel level) {
        save(level);
        syncAll(level);
    }

    public static void refreshBlocks(ServerLevel level, MainSelection selection) {
        selection.blocks.clear();
        BlockPos.betweenClosedStream(
                selection.bounds.minX(), selection.bounds.minY(), selection.bounds.minZ(),
                selection.bounds.maxX(), selection.bounds.maxY(), selection.bounds.maxZ()
        ).forEach(pos -> {
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                return;
            }
            String key = PositionKey.of(pos);
            SavedBlock block = new SavedBlock(
                    key,
                    BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(),
                    state.toString(),
                    SelectionAlgorithms.blockColor(state, level, pos)
            );
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof Container container) {
                Map<String, Integer> counts = new HashMap<>();
                for (int slot = 0; slot < container.getContainerSize(); slot++) {
                    ItemStack stack = container.getItem(slot);
                    if (!stack.isEmpty()) {
                        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                        counts.merge(itemId, stack.getCount(), Integer::sum);
                    }
                }
                counts.forEach((itemId, count) -> block.inventory.add(new InventoryEntry(itemId, count)));
            }
            selection.blocks.put(key, block);
        });
    }

    public static SelectionDatabase refreshIntersectingView(ServerLevel level, MainSelection source) {
        SelectionDatabase database = database(level);
        for (MainSelection candidate : database.all()) {
            if (candidate.id == source.id || candidate.bounds.intersectsStrict(source.bounds)) {
                refreshBlocks(level, candidate);
            }
        }
        save(level);
        syncAll(level);
        return database.intersectingView(source);
    }

    public static void sync(ServerPlayer player) {
        SelectionDatabase database = database(player.serverLevel());
        PacketDistributor.sendToPlayer(player, new SyncSelectionsPayload(DiagramDataCodec.databaseToJson(database)));
    }

    public static void syncAll(ServerLevel level) {
        SelectionDatabase database = database(level);
        SyncSelectionsPayload payload = new SyncSelectionsPayload(DiagramDataCodec.databaseToJson(database));
        for (ServerPlayer player : level.players()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    public static Path exportDirectory() {
        return FMLPaths.GAMEDIR.get().resolve("expstrsch");
    }

    public static Path pathFor(ServerLevel level) {
        String safe = dimensionKey(level).replace(':', '_').replace('/', '_').replace('\\', '_');
        return selectionDirectory(level).resolve("selections-" + safe + ".json");
    }

    public static String dimensionKey(ServerLevel level) {
        return level.dimension().location().toString();
    }

    private static String storageKey(ServerLevel level) {
        return selectionDirectory(level).toAbsolutePath().normalize() + "|" + dimensionKey(level);
    }

    private static Path selectionDirectory(ServerLevel level) {
        return level.getServer().getWorldPath(LevelResource.ROOT).resolve(NeoStructureMapper.MOD_ID);
    }

    private static Path legacyPathFor(ServerLevel level) {
        String safe = dimensionKey(level).replace(':', '_').replace('/', '_').replace('\\', '_');
        return exportDirectory().resolve("selections-" + safe + ".json");
    }

    private static SelectionDatabase load(ServerLevel level) {
        Path path = pathFor(level);
        if (!Files.exists(path)) {
            Path legacyPath = legacyPathFor(level);
            if (Files.exists(legacyPath)) {
                path = legacyPath;
            }
        }
        if (!Files.exists(path)) {
            return new SelectionDatabase();
        }
        try {
            String json = Files.readString(path, StandardCharsets.UTF_8);
            JsonParser.parseString(json);
            return DiagramDataCodec.databaseFromJson(json);
        } catch (RuntimeException | IOException ex) {
            NeoStructureMapper.LOGGER.error("Failed to load selection database {}", path, ex);
            quarantineCorruptFile(path);
            return new SelectionDatabase();
        }
    }

    private static void quarantineCorruptFile(Path path) {
        try {
            if (!Files.exists(path)) {
                return;
            }
            Path backup = path.resolveSibling(path.getFileName() + ".corrupt-" + LocalDateTime.now().format(BACKUP_TIME));
            Files.move(path, backup, StandardCopyOption.REPLACE_EXISTING);
            NeoStructureMapper.LOGGER.warn("Moved unreadable selection database to {}", backup);
        } catch (IOException backupError) {
            NeoStructureMapper.LOGGER.error("Failed to preserve unreadable selection database {}", path, backupError);
        }
    }

    private static void save(ServerLevel level) {
        Path path = pathFor(level);
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(temp, DiagramDataCodec.databaseToJson(database(level)), StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            try {
                Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            NeoStructureMapper.LOGGER.error("Failed to save selection database {}", path, ex);
            try {
                Files.deleteIfExists(temp);
            } catch (IOException cleanupError) {
                NeoStructureMapper.LOGGER.warn("Failed to remove incomplete selection database temp file {}", temp, cleanupError);
            }
        }
    }

}
