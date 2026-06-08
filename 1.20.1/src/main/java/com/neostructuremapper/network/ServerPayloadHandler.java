package com.neostructuremapper.network;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.neostructuremapper.NSMServerConfig;
import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.data.BlockAnnotation;
import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.data.MainSelection;
import com.neostructuremapper.data.SelectionAlgorithms;
import com.neostructuremapper.data.SelectionBounds;
import com.neostructuremapper.data.SelectionDatabase;
import com.neostructuremapper.data.SelectionStorage;
import com.neostructuremapper.data.SubSelection;
import com.neostructuremapper.export.EssExporter;
import com.neostructuremapper.network.payload.DiagramActionPayload;
import com.neostructuremapper.network.payload.DiagramNoticePayload;
import com.neostructuremapper.network.payload.ExportEssPayload;
import com.neostructuremapper.network.payload.OpenDiagramPayload;
import com.neostructuremapper.network.payload.OpenImportPayload;
import com.neostructuremapper.registry.ModItems;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

public final class ServerPayloadHandler {
    private ServerPayloadHandler() {
    }

    public static void handleAction(DiagramActionPayload payload, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        ServerPlayer player = context.getSender();
        if (player == null) {
            context.setPacketHandled(true);
            return;
        }
        context.enqueueWork(() -> handleActionOnServer(payload, player));
        context.setPacketHandled(true);
    }

    private static void handleActionOnServer(DiagramActionPayload payload, ServerPlayer player) {
        try {
            JsonObject json = JsonParser.parseString(payload.json()).getAsJsonObject();
            switch (payload.action()) {
                case "update_block" -> updateBlock(player, json);
                case "rename_main" -> renameMain(player, json);
                case "add_sub" -> addSubSelection(player, json);
                case "delete_sub" -> deleteSubSelection(player, json);
                case "rename_sub" -> renameSubSelection(player, json);
                case "export_portable" -> exportPortable(player, json);
                case "export_ess" -> exportEss(player, json);
                case "import_ess" -> importEss(player, json);
                case "refresh_import" -> openImport(player);
                default -> player.displayClientMessage(Component.translatable("message.neostructuremapper.unknown_action", payload.action()), true);
            }
        } catch (RuntimeException ex) {
            NeoStructureMapper.LOGGER.warn("Ignored invalid diagram action payload for {}", payload.action(), ex);
            player.displayClientMessage(Component.translatable("message.neostructuremapper.invalid_action_payload"), true);
            sendNotice(player, DiagramNoticePayload.noArgument("message.neostructuremapper.invalid_action_payload", true));
        }
    }

    private static void updateBlock(ServerPlayer player, JsonObject json) {
        Optional<MainSelection> source = sourceSelection(player, json, false);
        if (source.isEmpty()) {
            return;
        }
        BlockAnnotation annotation = BlockAnnotation.fromJson(json.getAsJsonObject("annotation"));
        MainSelection selection = source.get();
        if (!selection.bounds.containsKey(annotation.pos) || !selection.blocks.containsKey(annotation.pos)) {
            return;
        }
        selection.putAnnotation(annotation);
        persistSource(player, json, selection, false);
    }

    private static void renameMain(ServerPlayer player, JsonObject json) {
        Optional<MainSelection> source = sourceSelection(player, json, false);
        if (source.isEmpty()) {
            return;
        }
        MainSelection selection = source.get();
        selection.name = json.get("name").getAsString().trim();
        persistSource(player, json, selection, true);
    }

    private static void addSubSelection(ServerPlayer player, JsonObject json) {
        Optional<MainSelection> source = sourceSelection(player, json, false);
        if (source.isEmpty()) {
            return;
        }
        MainSelection selection = source.get();
        int colorIndex = json.get("colorIndex").getAsInt();
        SelectionBounds bounds = SelectionBounds.fromJson(json.getAsJsonObject("bounds"));
        if (!selection.bounds.contains(bounds)) {
            return;
        }
        selection.addSubSelection(bounds, colorIndex, SelectionAlgorithms.dyeColor(colorIndex));
        persistSource(player, json, selection, true);
    }

    private static void deleteSubSelection(ServerPlayer player, JsonObject json) {
        Optional<MainSelection> source = sourceSelection(player, json, false);
        if (source.isEmpty()) {
            return;
        }
        MainSelection selection = source.get();
        int subId = json.get("subId").getAsInt();
        selection.subSelections.removeIf(sub -> sub.id == subId);
        persistSource(player, json, selection, true);
    }

    private static void renameSubSelection(ServerPlayer player, JsonObject json) {
        Optional<MainSelection> source = sourceSelection(player, json, false);
        if (source.isEmpty()) {
            return;
        }
        MainSelection selection = source.get();
        int subId = json.get("subId").getAsInt();
        for (SubSelection subSelection : selection.subSelections) {
            if (subSelection.id == subId) {
                subSelection.name = json.get("name").getAsString().trim();
                break;
            }
        }
        persistSource(player, json, selection, true);
    }

    private static void exportPortable(ServerPlayer player, JsonObject json) {
        Optional<MainSelection> source = sourceSelection(player, json, true);
        if (source.isEmpty()) {
            return;
        }
        ItemStack stack = new ItemStack(ModItems.PORTABLE_DIAGRAM.get());
        DiagramDataCodec.writePortable(stack, source.get());
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        player.displayClientMessage(Component.translatable("message.neostructuremapper.export_portable"), true);
        sendNotice(player, DiagramNoticePayload.noArgument("message.neostructuremapper.export_portable", false));
    }

    private static void exportEss(ServerPlayer player, JsonObject json) {
        Optional<MainSelection> source = sourceSelection(player, json, true);
        if (source.isEmpty()) {
            return;
        }
        try {
            Path path = EssExporter.export(source.get());
            String pathText = path.toAbsolutePath().normalize().toString();
            player.displayClientMessage(Component.translatable("message.neostructuremapper.export_ess", pathText), true);
            sendNotice(player, new DiagramNoticePayload("message.neostructuremapper.export_ess", pathText, false));
            ModNetworking.sendToPlayer(player, ExportEssPayload.fromSelection(source.get()));
        } catch (IOException ex) {
            String message = String.valueOf(ex.getMessage());
            player.displayClientMessage(Component.translatable("message.neostructuremapper.export_ess_failed", message), true);
            sendNotice(player, new DiagramNoticePayload("message.neostructuremapper.export_ess_failed", message, true));
        }
    }

    private static void importEss(ServerPlayer player, JsonObject json) {
        if (!NSMServerConfig.isEssImportEnabled()) {
            player.displayClientMessage(Component.translatable("message.neostructuremapper.ess_import_disabled"), true);
            return;
        }
        try {
            String source = json.has("source") ? json.get("source").getAsString() : "server";
            MainSelection imported;
            if ("client".equals(source)) {
                imported = DiagramDataCodec.selectionFromJson(json.get("selection").getAsString());
            } else {
                if (!NSMServerConfig.canReadServerEssFiles(player)) {
                    player.displayClientMessage(Component.translatable("message.neostructuremapper.server_ess_import_disabled"), true);
                    return;
                }
                imported = EssExporter.importSelection(json.get("file").getAsString());
            }
            ItemStack structureDiagram = findStructureDiagram(player);
            if (structureDiagram.isEmpty()) {
                player.displayClientMessage(Component.translatable("message.neostructuremapper.import_requires_diagram"), true);
                return;
            }
            if (!player.getAbilities().instabuild) {
                structureDiagram.shrink(1);
            }
            ItemStack portable = new ItemStack(ModItems.PORTABLE_DIAGRAM.get());
            DiagramDataCodec.writePortable(portable, imported);
            if (!player.getInventory().add(portable)) {
                player.drop(portable, false);
            }
            player.displayClientMessage(Component.translatable("message.neostructuremapper.import_ess"), true);
        } catch (IOException | RuntimeException ex) {
            player.displayClientMessage(Component.translatable("message.neostructuremapper.import_ess_failed", String.valueOf(ex.getMessage())), true);
        }
    }

    private static void openImport(ServerPlayer player) {
        if (!NSMServerConfig.isEssImportEnabled()) {
            player.displayClientMessage(Component.translatable("message.neostructuremapper.ess_import_disabled"), true);
            return;
        }
        ModNetworking.sendToPlayer(player, OpenImportPayload.fromFiles(NSMServerConfig.canReadServerEssFiles(player)));
    }

    private static Optional<MainSelection> sourceSelection(ServerPlayer player, JsonObject json, boolean refreshBlocks) {
        boolean portable = json.has("portable") && json.get("portable").getAsBoolean();
        if (portable) {
            ItemStack stack = portableStack(player, json.get("selectedSlot").getAsInt());
            Optional<MainSelection> selection = DiagramDataCodec.readPortable(stack);
            if (selection.isEmpty()) {
                player.displayClientMessage(Component.translatable("message.neostructuremapper.portable_data_missing"), true);
                sendNotice(player, DiagramNoticePayload.noArgument("message.neostructuremapper.portable_data_missing", true));
            }
            return selection;
        }
        int sourceId = json.get("sourceId").getAsInt();
        SelectionDatabase database = SelectionStorage.database(player.serverLevel());
        MainSelection selection = database.get(sourceId);
        if (selection == null) {
            player.displayClientMessage(Component.translatable("message.neostructuremapper.main_missing"), true);
            sendNotice(player, DiagramNoticePayload.noArgument("message.neostructuremapper.main_missing", true));
            return Optional.empty();
        }
        if (refreshBlocks) {
            SelectionStorage.refreshBlocks(player.serverLevel(), selection);
        }
        return Optional.of(selection);
    }

    private static void persistSource(ServerPlayer player, JsonObject json, MainSelection selection, boolean reopen) {
        boolean portable = json.has("portable") && json.get("portable").getAsBoolean();
        if (portable) {
            ItemStack stack = portableStack(player, json.get("selectedSlot").getAsInt());
            if (!stack.isEmpty()) {
                DiagramDataCodec.writePortable(stack, selection);
                if (reopen) {
                    ModNetworking.sendToPlayer(player, OpenDiagramPayload.portable(selection, json.get("selectedSlot").getAsInt()));
                }
            }
        } else {
            SelectionStorage.saveAndSync(player.serverLevel());
            if (reopen) {
                SelectionDatabase view = SelectionStorage.database(player.serverLevel()).intersectingView(selection);
                ModNetworking.sendToPlayer(player, OpenDiagramPayload.world(selection, DiagramDataCodec.databaseToJson(view)));
            }
        }
    }

    private static ItemStack portableStack(Player player, int selectedSlot) {
        Inventory inventory = player.getInventory();
        if (selectedSlot >= 0 && selectedSlot < inventory.getContainerSize()) {
            ItemStack stack = inventory.getItem(selectedSlot);
            if (stack.is(ModItems.PORTABLE_DIAGRAM.get())) {
                return stack;
            }
        }
        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.is(ModItems.PORTABLE_DIAGRAM.get())) {
            return mainHand;
        }
        ItemStack offHand = player.getOffhandItem();
        return offHand.is(ModItems.PORTABLE_DIAGRAM.get()) ? offHand : ItemStack.EMPTY;
    }

    private static ItemStack findStructureDiagram(Player player) {
        ItemStack main = player.getMainHandItem();
        if (main.is(ModItems.STRUCTURE_DIAGRAM.get())) {
            return main;
        }
        ItemStack offhand = player.getOffhandItem();
        if (offhand.is(ModItems.STRUCTURE_DIAGRAM.get())) {
            return offhand;
        }
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(ModItems.STRUCTURE_DIAGRAM.get())) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static void sendNotice(ServerPlayer player, DiagramNoticePayload payload) {
        ModNetworking.sendToPlayer(player, payload);
    }
}
