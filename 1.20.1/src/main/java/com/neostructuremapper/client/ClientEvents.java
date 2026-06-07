package com.neostructuremapper.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.neostructuremapper.data.MainSelection;
import com.neostructuremapper.data.SelectionBounds;
import com.neostructuremapper.data.SubSelection;
import com.neostructuremapper.item.SelectionWandItem;
import com.neostructuremapper.registry.ModItems;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class ClientEvents {
    private ClientEvents() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        ItemStack hand = minecraft.player.getMainHandItem();
        if (!hand.is(ModItems.SELECTION_WAND.get())) {
            hand = minecraft.player.getOffhandItem();
        }
        if (!hand.is(ModItems.SELECTION_WAND.get())) {
            return;
        }
        PoseStack poseStack = event.getPoseStack();
        Camera camera = event.getCamera();
        Vec3 cameraPos = camera.getPosition();
        poseStack.pushPose();
        poseStack.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);
        MultiBufferSource.BufferSource buffer = minecraft.renderBuffers().bufferSource();
        var consumer = buffer.getBuffer(RenderType.lines());
        for (MainSelection selection : ClientSelectionCache.database().all()) {
            renderBounds(poseStack, consumer, selection.bounds, 0.1F, 0.72F, 1.0F, 0.85F);
            for (SubSelection subSelection : selection.subSelections) {
                int color = subSelection.colorArgb;
                renderBounds(poseStack, consumer, subSelection.bounds,
                        ((color >> 16) & 255) / 255.0F,
                        ((color >> 8) & 255) / 255.0F,
                        (color & 255) / 255.0F,
                        0.8F);
            }
        }
        BlockPos start = SelectionWandItem.pendingStart(hand, minecraft.level.dimension().location().toString());
        if (start != null && minecraft.hitResult instanceof BlockHitResult blockHit && minecraft.hitResult.getType() == HitResult.Type.BLOCK) {
            renderBounds(poseStack, consumer, SelectionBounds.between(start, blockHit.getBlockPos()), 1.0F, 0.76F, 0.16F, 1.0F);
        }
        buffer.endBatch(RenderType.lines());
        poseStack.popPose();
    }

    private static void renderBounds(PoseStack poseStack, com.mojang.blaze3d.vertex.VertexConsumer consumer, SelectionBounds bounds, float r, float g, float b, float a) {
        AABB box = new AABB(bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX() + 1.0D, bounds.maxY() + 1.0D, bounds.maxZ() + 1.0D);
        LevelRenderer.renderLineBox(poseStack, consumer, box, r, g, b, a);
    }
}
