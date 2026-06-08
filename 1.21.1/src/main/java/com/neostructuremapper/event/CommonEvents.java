package com.neostructuremapper.event;

import com.neostructuremapper.NSMServerConfig;
import com.neostructuremapper.block.StructureDiagramBlock;
import com.neostructuremapper.data.MainSelection;
import com.neostructuremapper.data.SelectionDatabase;
import com.neostructuremapper.data.SelectionStorage;
import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.network.payload.OpenDiagramPayload;
import com.neostructuremapper.registry.ModBlocks;
import com.neostructuremapper.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class CommonEvents {
    private CommonEvents() {
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        ItemStack stack = player.getMainHandItem();
        if (!stack.is(ModItems.SELECTION_WAND.get())) {
            return;
        }
        if (!NSMServerConfig.canUseSelectionWand(player)) {
            player.displayClientMessage(Component.translatable("message.neostructuremapper.selection_wand_requires_admin"), true);
            event.setCanceled(true);
            return;
        }
        if (SelectionStorage.deleteMainSelectionAt(level, player, event.getPos())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockState state = level.getBlockState(event.getPos());
        if (!state.is(ModBlocks.STRUCTURE_DIAGRAM_BLOCK.get())) {
            return;
        }
        if (!NSMServerConfig.canOpenStructureDiagram(player)) {
            player.displayClientMessage(Component.translatable("message.neostructuremapper.structure_diagram_requires_admin"), true);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        Direction facing = state.getValue(StructureDiagramBlock.FACING);
        BlockPos attachedBlock = event.getPos().relative(facing.getOpposite());
        SelectionDatabase database = SelectionStorage.database(level);
        MainSelection selection = database.containing(attachedBlock);
        if (selection == null) {
            player.displayClientMessage(Component.translatable("message.neostructuremapper.structure_diagram_no_selection"), true);
        } else {
            SelectionDatabase view = SelectionStorage.refreshIntersectingView(level, selection);
            PacketDistributor.sendToPlayer(player, OpenDiagramPayload.world(selection, DiagramDataCodec.databaseToJson(view)));
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    @SubscribeEvent
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SelectionStorage.sync(player);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SelectionStorage.sync(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SelectionStorage.sync(player);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        SelectionStorage.clearCache();
    }
}
