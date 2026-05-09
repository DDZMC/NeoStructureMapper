package com.neostructuremapper.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.neostructuremapper.NSMConfig;
import com.neostructuremapper.data.MainSelection;
import com.neostructuremapper.data.SavedBlock;
import com.neostructuremapper.data.SelectionAlgorithms;
import com.neostructuremapper.data.SelectionBounds;
import com.neostructuremapper.data.SelectionDatabase;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.RenderShape;
import org.joml.Vector3f;

public final class ClientSceneRenderer {
    private ClientSceneRenderer() {
    }

    public static List<SceneBlock> collect(MainSelection source, SelectionDatabase context, boolean portable) {
        Map<String, SceneBlock> blocks = new LinkedHashMap<>();
        for (SavedBlock block : source.blocks.values()) {
            blocks.put(block.pos, new SceneBlock(block, source));
        }
        if (!portable && context != null) {
            for (MainSelection candidate : context.all()) {
                if (candidate.id != source.id && candidate.bounds.intersectsStrict(source.bounds)) {
                    for (SavedBlock block : candidate.blocks.values()) {
                        blocks.putIfAbsent(block.pos, new SceneBlock(block, candidate));
                    }
                }
            }
        }
        return new ArrayList<>(blocks.values());
    }

    public static SelectionBounds bounds(List<SceneBlock> blocks, SelectionBounds fallback) {
        if (blocks.isEmpty()) {
            return fallback;
        }
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (SceneBlock sceneBlock : blocks) {
            BlockPos pos = sceneBlock.block.blockPos();
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        return new SelectionBounds(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public static List<ProjectedBlock> project(List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch) {
        List<ProjectedBlock> projected = new ArrayList<>();
        float scale = scale(bounds, areaW, areaH, zoom);
        float centerX = areaX + areaW / 2.0F;
        float centerY = areaY + areaH / 2.0F;
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);
        float cosY = (float) Math.cos(yawRad);
        float sinY = (float) Math.sin(yawRad);
        float cosP = (float) Math.cos(pitchRad);
        float sinP = (float) Math.sin(pitchRad);
        float boundsCenterX = (bounds.minX() + bounds.maxX() + 1) / 2.0F;
        float boundsCenterY = (bounds.minY() + bounds.maxY() + 1) / 2.0F;
        float boundsCenterZ = (bounds.minZ() + bounds.maxZ() + 1) / 2.0F;
        for (SceneBlock block : blocks) {
            BlockPos pos = block.block.blockPos();
            float x = pos.getX() + 0.5F - boundsCenterX;
            float y = pos.getY() + 0.5F - boundsCenterY;
            float z = pos.getZ() + 0.5F - boundsCenterZ;
            float rx = x * cosY + z * sinY;
            float rz = -x * sinY + z * cosY;
            float ry = y * cosP - rz * sinP;
            float depth = y * sinP + rz * cosP;
            int sx = Math.round(centerX + rx * scale);
            int sy = Math.round(centerY - ry * scale);
            projected.add(new ProjectedBlock(block, sx, sy, depth));
        }
        projected.sort((a, b) -> Float.compare(a.depth, b.depth));
        return projected;
    }

    public static void render(GuiGraphics graphics, List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, int onionLayer, String highlightedKey) {
        Map<String, Integer> depths = shellDepths(blocks);
        render(graphics, blocks, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, highlightedKey, (block, depth, maxDepth) -> depth < onionLayer ? NSMConfig.ONION_TRANSPARENCY.get().floatValue() : 1.0F, depths, true);
    }

    public static void render(GuiGraphics graphics, List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, String highlightedKey, BlockAlpha alphaProvider) {
        render(graphics, blocks, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, highlightedKey, alphaProvider, true);
    }

    public static void render(GuiGraphics graphics, List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, String highlightedKey, BlockAlpha alphaProvider, boolean scissor) {
        render(graphics, blocks, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, highlightedKey, alphaProvider, shellDepths(blocks), scissor);
    }

    public static int pickRadius(SelectionBounds bounds, int areaW, int areaH, float zoom) {
        return Math.max(10, Math.round(scale(bounds, areaW, areaH, zoom) * 0.62F));
    }

    private static void render(GuiGraphics graphics, List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, String highlightedKey, BlockAlpha alphaProvider, Map<String, Integer> depths, boolean scissor) {
        if (blocks.isEmpty()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        int maxDepth = SelectionAlgorithms.maxDepth(depths);
        float scale = scale(bounds, areaW, areaH, zoom);
        float boundsCenterX = (bounds.minX() + bounds.maxX() + 1) / 2.0F;
        float boundsCenterY = (bounds.minY() + bounds.maxY() + 1) / 2.0F;
        float boundsCenterZ = (bounds.minZ() + bounds.maxZ() + 1) / 2.0F;

        graphics.flush();
        if (scissor) {
            graphics.enableScissor(areaX, areaY, areaX + areaW, areaY + areaH);
        }
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setupGui3DDiffuseLighting(new Vector3f(0.4F, 1.0F, -0.6F), new Vector3f(-0.4F, 1.0F, 0.6F));
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(areaX + areaW / 2.0F, areaY + areaH / 2.0F, 460.0F);
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        for (SceneBlock block : blocks) {
            int depth = depths.getOrDefault(block.block.pos, 0);
            float alpha = Math.max(0.0F, Math.min(1.0F, alphaProvider.alpha(block, depth, maxDepth)));
            if (alpha >= 0.999F) {
                renderBlock(graphics, minecraft, pose, boundsCenterX, boundsCenterY, boundsCenterZ, highlightedKey, block, 1.0F);
            }
        }
        graphics.flush();
        RenderSystem.depthMask(false);
        List<SceneBlock> transparent = new ArrayList<>(blocks);
        transparent.sort((a, b) -> Float.compare(projectDepth(b, bounds, yaw, pitch), projectDepth(a, bounds, yaw, pitch)));
        for (SceneBlock block : transparent) {
            int depth = depths.getOrDefault(block.block.pos, 0);
            float alpha = Math.max(0.0F, Math.min(1.0F, alphaProvider.alpha(block, depth, maxDepth)));
            if (alpha > 0.01F && alpha < 0.999F) {
                renderBlock(graphics, minecraft, pose, boundsCenterX, boundsCenterY, boundsCenterZ, highlightedKey, block, alpha);
            }
        }
        graphics.flush();
        RenderSystem.depthMask(true);
        RenderSystem.clear(256, Minecraft.ON_OSX);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        pose.popPose();
        if (scissor) {
            graphics.disableScissor();
        }
    }

    private static void renderBlock(GuiGraphics graphics, Minecraft minecraft, PoseStack pose, float boundsCenterX, float boundsCenterY, float boundsCenterZ, String highlightedKey, SceneBlock block, float alpha) {
        if (block.block.blockState().getRenderShape() == RenderShape.INVISIBLE) {
            return;
        }
        pose.pushPose();
        BlockPos pos = block.block.blockPos();
        pose.translate(pos.getX() - boundsCenterX, pos.getY() - boundsCenterY, pos.getZ() - boundsCenterZ);
        if (highlightedKey != null && highlightedKey.equals(block.block.pos)) {
            pose.translate(-0.025F, -0.025F, -0.025F);
            pose.scale(1.05F, 1.05F, 1.05F);
        }
        if (alpha < 0.999F) {
            MultiBufferSource source = renderType -> new AlphaVertexConsumer(graphics.bufferSource().getBuffer(RenderType.translucent()), Math.round(alpha * 255.0F));
            minecraft.getBlockRenderer().renderSingleBlock(block.block.blockState(), pose, source, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, net.neoforged.neoforge.client.model.data.ModelData.EMPTY, RenderType.translucent());
        } else {
            minecraft.getBlockRenderer().renderSingleBlock(block.block.blockState(), pose, graphics.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        }
        pose.popPose();
    }

    private static float projectDepth(SceneBlock block, SelectionBounds bounds, float yaw, float pitch) {
        BlockPos pos = block.block.blockPos();
        float x = pos.getX() + 0.5F - (bounds.minX() + bounds.maxX() + 1) / 2.0F;
        float y = pos.getY() + 0.5F - (bounds.minY() + bounds.maxY() + 1) / 2.0F;
        float z = pos.getZ() + 0.5F - (bounds.minZ() + bounds.maxZ() + 1) / 2.0F;
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);
        float rz = -x * (float) Math.sin(yawRad) + z * (float) Math.cos(yawRad);
        return y * (float) Math.sin(pitchRad) + rz * (float) Math.cos(pitchRad);
    }

    private record AlphaVertexConsumer(VertexConsumer delegate, int alpha) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            delegate.setColor(red, green, blue, this.alpha);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            delegate.setNormal(x, y, z);
            return this;
        }
    }

    private static float scale(SelectionBounds bounds, int areaW, int areaH, float zoom) {
        float largest = Math.max(bounds.sizeX(), Math.max(bounds.sizeY(), bounds.sizeZ()));
        float base = Math.min(areaW, areaH) / Math.max(2.0F, largest + 2.0F);
        return Math.max(10.0F, base * zoom);
    }

    private static Map<String, Integer> shellDepths(List<SceneBlock> blocks) {
        List<SavedBlock> saved = new ArrayList<>();
        for (SceneBlock block : blocks) {
            saved.add(block.block);
        }
        return SelectionAlgorithms.shellDepths(saved);
    }

    public record SceneBlock(SavedBlock block, MainSelection owner) {
    }

    public record ProjectedBlock(SceneBlock sceneBlock, int x, int y, float depth) {
    }

    @FunctionalInterface
    public interface BlockAlpha {
        float alpha(SceneBlock block, int depth, int maxDepth);
    }
}
