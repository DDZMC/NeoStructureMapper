package com.neostructuremapper.item;

import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.network.payload.OpenDiagramPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

public final class PortableDiagramItem extends Item {
    public PortableDiagramItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
        ItemStack usedStack = player.getItemInHand(usedHand);
        ItemStack mainHand = player.getMainHandItem();
        ItemStack stack = mainHand.is(this) ? mainHand : usedStack;
        int selectedSlot = mainHand.is(this) ? player.getInventory().selected : -1;
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            DiagramDataCodec.readPortable(stack).ifPresentOrElse(selection -> PacketDistributor.sendToPlayer(serverPlayer,
                            OpenDiagramPayload.portable(selection, selectedSlot)),
                    () -> player.displayClientMessage(Component.translatable("message.neostructuremapper.portable_no_data"), true));
        }
        return InteractionResultHolder.success(usedStack);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return DiagramDataCodec.readPortable(stack).isPresent() || super.isFoil(stack);
    }
}
