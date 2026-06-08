package com.neostructuremapper.item;

import com.neostructuremapper.NSMServerConfig;
import com.neostructuremapper.data.SelectionBounds;
import com.neostructuremapper.data.SelectionStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;

public final class SelectionWandItem extends Item {
    private static final String START_X = "SelectionStartX";
    private static final String START_Y = "SelectionStartY";
    private static final String START_Z = "SelectionStartZ";
    private static final String START_DIM = "SelectionStartDimension";

    public SelectionWandItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return true;
    }

    @Override
    public ItemStack getCraftingRemainingItem(ItemStack itemStack) {
        return new ItemStack(this);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(context.getLevel() instanceof ServerLevel level) || !(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.PASS;
        }
        if (!NSMServerConfig.canUseSelectionWand(player)) {
            player.displayClientMessage(Component.translatable("message.neostructuremapper.selection_wand_requires_admin"), true);
            return InteractionResult.FAIL;
        }
        ItemStack stack = context.getItemInHand();
        BlockPos clicked = context.getClickedPos();
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        String dimension = SelectionStorage.dimensionKey(level);
        if (player.isShiftKeyDown() && tag.contains(START_DIM) && dimension.equals(tag.getString(START_DIM))) {
            clearStart(stack);
            player.displayClientMessage(Component.translatable("message.neostructuremapper.main_cancelled"), true);
            return InteractionResult.SUCCESS;
        }
        if (!tag.contains(START_DIM) || !dimension.equals(tag.getString(START_DIM))) {
            setStart(stack, clicked, dimension);
            player.displayClientMessage(Component.translatable("message.neostructuremapper.main_start", clicked.toShortString()), true);
            return InteractionResult.SUCCESS;
        }
        BlockPos start = new BlockPos(tag.getInt(START_X), tag.getInt(START_Y), tag.getInt(START_Z));
        clearStart(stack);
        SelectionStorage.addMainSelection(level, player, SelectionBounds.between(start, clicked));
        return InteractionResult.SUCCESS;
    }

    public static BlockPos pendingStart(ItemStack stack, String dimension) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.contains(START_DIM) || !dimension.equals(tag.getString(START_DIM))) {
            return null;
        }
        return new BlockPos(tag.getInt(START_X), tag.getInt(START_Y), tag.getInt(START_Z));
    }

    private static void setStart(ItemStack stack, BlockPos pos, String dimension) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putInt(START_X, pos.getX());
        tag.putInt(START_Y, pos.getY());
        tag.putInt(START_Z, pos.getZ());
        tag.putString(START_DIM, dimension);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static void clearStart(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.remove(START_X);
        tag.remove(START_Y);
        tag.remove(START_Z);
        tag.remove(START_DIM);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
}
