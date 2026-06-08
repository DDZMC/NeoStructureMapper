package com.neostructuremapper.item;

import com.neostructuremapper.block.StructureDiagramBlock;
import com.neostructuremapper.NSMServerConfig;
import com.neostructuremapper.network.payload.OpenImportPayload;
import com.neostructuremapper.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;

public final class StructureDiagramItem extends Item {
    public StructureDiagramItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player != null && player.isShiftKeyDown()) {
            if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
                openImport(serverPlayer);
            }
            return InteractionResult.SUCCESS;
        }
        BlockPos placePos = context.getClickedPos().relative(context.getClickedFace());
        BlockState targetState = level.getBlockState(placePos);
        if (!targetState.isAir()) {
            if (player != null) {
                player.displayClientMessage(Component.translatable("message.neostructuremapper.structure_diagram_place_empty"), true);
            }
            return InteractionResult.FAIL;
        }
        if (!level.getBlockState(context.getClickedPos()).isFaceSturdy(level, context.getClickedPos(), context.getClickedFace())) {
            if (player != null) {
                player.displayClientMessage(Component.translatable("message.neostructuremapper.structure_diagram_place_support"), true);
            }
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide) {
            Direction attachedFace = context.getClickedFace();
            boolean placed = level.setBlockAndUpdate(placePos, ModBlocks.STRUCTURE_DIAGRAM_BLOCK.get().defaultBlockState().setValue(StructureDiagramBlock.FACING, attachedFace));
            if (!placed) {
                return InteractionResult.FAIL;
            }
            ItemStack stack = context.getItemInHand();
            if (player != null && !player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
        ItemStack stack = player.getItemInHand(usedHand);
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
                openImport(serverPlayer);
            }
            return InteractionResultHolder.success(stack);
        }
        return InteractionResultHolder.pass(stack);
    }

    private static void openImport(ServerPlayer player) {
        if (!NSMServerConfig.isEssImportEnabled()) {
            player.displayClientMessage(Component.translatable("message.neostructuremapper.ess_import_disabled"), true);
            return;
        }
        PacketDistributor.sendToPlayer(player, OpenImportPayload.fromFiles(NSMServerConfig.canReadServerEssFiles(player)));
    }
}
