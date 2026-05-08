package com.neostructuremapper.network;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.neostructuremapper.data.BlockAnnotation;
import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.data.MainSelection;
import com.neostructuremapper.data.SelectionAlgorithms;
import com.neostructuremapper.data.SelectionBounds;
import com.neostructuremapper.data.SelectionDatabase;
import com.neostructuremapper.data.SelectionStorage;
import com.neostructuremapper.data.SubSelection;
import com.neostructuremapper.export.EssExporter;
import com.neostructuremapper.export.PngExporter;
import com.neostructuremapper.network.payload.DiagramActionPayload;
import com.neostructuremapper.network.payload.OpenDiagramPayload;
import com.neostructuremapper.network.payload.OpenImportPayload;
import com.neostructuremapper.network.payload.SyncSelectionsPayload;
import com.neostructuremapper.registry.ModItems;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class ServerPayloadHandler {
    private ServerPayloadHandler() {
    }

    public static void handleAction(DiagramActionPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        JsonObject json = JsonParser.parseString(payload.json()).getAsJsonObject();
        switch (payload.action()) {
            case "update_block" -> updateBlock(player, json);
            case "rename_main" -> renameMain(player, json);
            case "add_sub" -> addSubSelection(player, json);
            case "delete_sub" -> deleteSubSelection(player, json);
            case "rename_sub" -> renameSubSelection(player, json);
            case "export_portable" -> exportPortable(player, json);
            case "export_ess" -> exportEss(player, json);
            case "export_png" -> exportPng(player, json);
            case "import_ess" -> importEss(player, json);
            default -> player.displayClientMessage(Component.literal("未知图解操作：" + payload.action()), true);
        }
    }

    public static void ignoreSync(SyncSelectionsPayload payload, IPayloadContext context) {
    }

    public static void ignoreOpenDiagram(OpenDiagramPayload payload, IPayloadContext context) {
    }

    public static void ignoreOpenImport(OpenImportPayload payload, IPayloadContext context) {
    }

    private static void updateBlock(ServerPlayer player, JsonObject json) {
        Optional<MainSelection> source = sourceSelection(player, json);
        if (source.isEmpty()) {
            return;
        }
        BlockAnnotation annotation = BlockAnnotation.fromJson(json.getAsJsonObject("annotation"));
        MainSelection selection = source.get();
        selection.putAnnotation(annotation);
        persistSource(player, json, selection, false);
    }

    private static void renameMain(ServerPlayer player, JsonObject json) {
        Optional<MainSelection> source = sourceSelection(player, json);
        if (source.isEmpty()) {
            return;
        }
        MainSelection selection = source.get();
        selection.name = json.get("name").getAsString().trim();
        persistSource(player, json, selection, true);
    }

    private static void addSubSelection(ServerPlayer player, JsonObject json) {
        Optional<MainSelection> source = sourceSelection(player, json);
        if (source.isEmpty()) {
            return;
        }
        MainSelection selection = source.get();
        int colorIndex = json.get("colorIndex").getAsInt();
        selection.addOrMergeSubSelection(SelectionBounds.fromJson(json.getAsJsonObject("bounds")), colorIndex, SelectionAlgorithms.dyeColor(colorIndex));
        persistSource(player, json, selection, true);
    }

    private static void deleteSubSelection(ServerPlayer player, JsonObject json) {
        Optional<MainSelection> source = sourceSelection(player, json);
        if (source.isEmpty()) {
            return;
        }
        MainSelection selection = source.get();
        int subId = json.get("subId").getAsInt();
        selection.subSelections.removeIf(sub -> sub.id == subId);
        persistSource(player, json, selection, true);
    }

    private static void renameSubSelection(ServerPlayer player, JsonObject json) {
        Optional<MainSelection> source = sourceSelection(player, json);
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
        Optional<MainSelection> source = sourceSelection(player, json);
        if (source.isEmpty()) {
            return;
        }
        ItemStack stack = new ItemStack(ModItems.PORTABLE_DIAGRAM.get());
        DiagramDataCodec.writePortable(stack, source.get());
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        player.displayClientMessage(Component.literal("已导出便携图解"), true);
    }

    private static void exportEss(ServerPlayer player, JsonObject json) {
        Optional<MainSelection> source = sourceSelection(player, json);
        if (source.isEmpty()) {
            return;
        }
        try {
            Path path = EssExporter.export(source.get(), player);
            player.displayClientMessage(Component.literal("已导出 ESS：" + path.getFileName()), true);
        } catch (IOException ex) {
            player.displayClientMessage(Component.literal("ESS 导出失败：" + ex.getMessage()), true);
        }
    }

    private static void exportPng(ServerPlayer player, JsonObject json) {
        Optional<MainSelection> source = sourceSelection(player, json);
        if (source.isEmpty()) {
            return;
        }
        try {
            Path path = PngExporter.export(source.get(), player);
            player.displayClientMessage(Component.literal("已导出 PNG：" + path.getFileName()), true);
        } catch (IOException ex) {
            player.displayClientMessage(Component.literal("PNG 导出失败：" + ex.getMessage()), true);
        }
    }

    private static void importEss(ServerPlayer player, JsonObject json) {
        String fileName = json.get("file").getAsString();
        try {
            MainSelection imported = EssExporter.importSelection(fileName);
            ItemStack structureDiagram = findStructureDiagram(player);
            if (structureDiagram.isEmpty()) {
                player.displayClientMessage(Component.literal("导入需要手持或携带结构图解"), true);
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
            player.displayClientMessage(Component.literal("已导入 ESS 并生成便携图解"), true);
        } catch (IOException | RuntimeException ex) {
            player.displayClientMessage(Component.literal("ESS 导入失败：" + ex.getMessage()), true);
        }
    }

    private static Optional<MainSelection> sourceSelection(ServerPlayer player, JsonObject json) {
        boolean portable = json.has("portable") && json.get("portable").getAsBoolean();
        if (portable) {
            ItemStack stack = portableStack(player, json.get("selectedSlot").getAsInt());
            Optional<MainSelection> selection = DiagramDataCodec.readPortable(stack);
            if (selection.isEmpty()) {
                player.displayClientMessage(Component.literal("便携图解数据不存在"), true);
            }
            return selection;
        }
        int sourceId = json.get("sourceId").getAsInt();
        SelectionDatabase database = SelectionStorage.database(player.serverLevel());
        MainSelection selection = database.get(sourceId);
        if (selection == null) {
            player.displayClientMessage(Component.literal("主选区不存在或已被删除"), true);
            return Optional.empty();
        }
        SelectionStorage.refreshBlocks(player.serverLevel(), selection);
        return Optional.of(selection);
    }

    private static void persistSource(ServerPlayer player, JsonObject json, MainSelection selection, boolean reopen) {
        boolean portable = json.has("portable") && json.get("portable").getAsBoolean();
        if (portable) {
            ItemStack stack = portableStack(player, json.get("selectedSlot").getAsInt());
            if (!stack.isEmpty()) {
                DiagramDataCodec.writePortable(stack, selection);
                if (reopen) {
                    PacketDistributor.sendToPlayer(player, OpenDiagramPayload.portable(selection, json.get("selectedSlot").getAsInt()));
                }
            }
        } else {
            SelectionStorage.saveAndSync(player.serverLevel());
            if (reopen) {
                PacketDistributor.sendToPlayer(player, OpenDiagramPayload.world(selection));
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
}
