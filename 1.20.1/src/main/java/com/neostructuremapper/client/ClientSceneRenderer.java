package com.neostructuremapper.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.neostructuremapper.NSMConfig;
import com.neostructuremapper.data.MainSelection;
import com.neostructuremapper.data.PositionKey;
import com.neostructuremapper.data.SavedBlock;
import com.neostructuremapper.data.SelectionAlgorithms;
import com.neostructuremapper.data.SelectionBounds;
import com.neostructuremapper.data.SelectionDatabase;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.client.RenderTypeHelper;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Vector3f;

public final class ClientSceneRenderer {
    private static final YOffsetProvider ZERO_Y_OFFSET = y -> 0.0F;
    private static final ThreadLocal<RenderTarget> ACTIVE_RENDER_TARGET = new ThreadLocal<>();
    private static boolean nonVisualizationLevelUnavailable;
    private static Level cachedNonVisualizationSource;
    private static Level cachedNonVisualizationLevel;
    private static final RenderType GUI_BLOCK_CUTOUT = GuiRenderTypes.blockCutout();
    private static final RenderType GUI_BLOCK_TRANSLUCENT = GuiRenderTypes.blockTranslucent();
    private static final RenderType GUI_ITEM_CUTOUT = GuiRenderTypes.itemCutout();
    private static final RenderType GUI_ITEM_TRANSLUCENT = GuiRenderTypes.itemTranslucent();
    private static final RenderType GUI_OVERLAY_QUADS = GuiRenderTypes.overlayQuads();

    private ClientSceneRenderer() {
    }

    public static void withRenderTarget(RenderTarget target, Runnable action) {
        RenderTarget previous = ACTIVE_RENDER_TARGET.get();
        ACTIVE_RENDER_TARGET.set(target);
        try {
            action.run();
        } finally {
            if (previous == null) {
                ACTIVE_RENDER_TARGET.remove();
            } else {
                ACTIVE_RENDER_TARGET.set(previous);
            }
        }
    }

    public static void bindActiveRenderTarget() {
        bindActiveTarget();
    }

    public static RenderType pngItemRenderType(RenderType renderType) {
        return GuiRenderTypes.itemRenderType(renderType);
    }

    private static void bindActiveTarget() {
        RenderTarget target = ACTIVE_RENDER_TARGET.get();
        if (target != null) {
            target.bindWrite(false);
        }
    }

    private abstract static class GuiRenderTypes extends RenderType {
        private static final OutputStateShard ACTIVE_TARGET = new OutputStateShard("neostructuremapper_active_target", ClientSceneRenderer::bindActiveTarget, ClientSceneRenderer::bindActiveTarget);

        private GuiRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize, boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }

        private static RenderType blockCutout() {
            return RenderType.create(
                    "neostructuremapper_gui_block_cutout",
                    DefaultVertexFormat.BLOCK,
                    VertexFormat.Mode.QUADS,
                    786432,
                    true,
                    false,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_CUTOUT_SHADER)
                            .setTextureState(BLOCK_SHEET)
                            .setLightmapState(LIGHTMAP)
                            .setOutputState(ACTIVE_TARGET)
                            .createCompositeState(true));
        }

        private static RenderType blockTranslucent() {
            return RenderType.create(
                    "neostructuremapper_gui_block_translucent",
                    DefaultVertexFormat.BLOCK,
                    VertexFormat.Mode.QUADS,
                    786432,
                    true,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_TRANSLUCENT_SHADER)
                            .setTextureState(BLOCK_SHEET)
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setLightmapState(LIGHTMAP)
                            .setWriteMaskState(COLOR_WRITE)
                            .setOutputState(ACTIVE_TARGET)
                            .createCompositeState(true));
        }

        private static RenderType itemCutout() {
            return RenderType.create(
                    "neostructuremapper_gui_item_cutout",
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    true,
                    false,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                            .setTextureState(BLOCK_SHEET)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setOutputState(ACTIVE_TARGET)
                            .createCompositeState(true));
        }

        private static RenderType itemTranslucent() {
            return RenderType.create(
                    "neostructuremapper_gui_item_translucent",
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    true,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL_SHADER)
                            .setTextureState(BLOCK_SHEET)
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setOutputState(ACTIVE_TARGET)
                            .createCompositeState(true));
        }

        private static RenderType itemRenderType(RenderType renderType) {
            if (renderType == Sheets.translucentCullBlockSheet() || renderType == Sheets.translucentItemSheet()) {
                return GUI_ITEM_TRANSLUCENT;
            }
            if (renderType == Sheets.cutoutBlockSheet()) {
                return GUI_ITEM_CUTOUT;
            }
            return renderType;
        }

        private static final Map<ResourceLocation, RenderType> ENTITY_TRANSLUCENT = new LinkedHashMap<>();

        private static RenderType guiEntityTranslucent(ResourceLocation texture) {
            return ENTITY_TRANSLUCENT.computeIfAbsent(texture, GuiRenderTypes::createEntityTranslucent);
        }

        private static RenderType createEntityTranslucent(ResourceLocation texture) {
            return RenderType.create(
                    "neostructuremapper_gui_entity_translucent",
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    true,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setOutputState(ACTIVE_TARGET)
                            .createCompositeState(true));
        }

        private static RenderType overlayQuads() {
            return RenderType.create(
                    "neostructuremapper_gui_overlay_quads",
                    DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS,
                    4096,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(POSITION_COLOR_SHADER)
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setWriteMaskState(COLOR_WRITE)
                            .setOutputState(ACTIVE_TARGET)
                            .createCompositeState(false));
        }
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
        return project(blocks, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, 0.0F, 0.0F);
    }

    public static List<ProjectedBlock> project(List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, float panX, float panY) {
        List<ProjectedBlock> projected = new ArrayList<>();
        Geometry geometry = geometry(bounds, areaW, areaH, zoom);
        for (SceneBlock block : blocks) {
            BlockPos pos = block.block.blockPos();
            ProjectedPoint point = projectPoint(geometry, pos.getX() + 0.5F, pos.getY() + 0.5F, pos.getZ() + 0.5F, areaX, areaY, areaW, areaH, yaw, pitch, panX, panY);
            projected.add(new ProjectedBlock(block, point.x, point.y, point.depth));
        }
        projected.sort((a, b) -> Float.compare(a.depth, b.depth));
        return projected;
    }

    public static List<ProjectedBlock> projectLayered(List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, float panX, float panY, Integer focusY) {
        List<ProjectedBlock> projected = new ArrayList<>();
        Geometry geometry = layeredGeometry(bounds, areaW, areaH, zoom, focusY);
        for (SceneBlock block : blocks) {
            BlockPos pos = block.block.blockPos();
            float yOffset = layeredOffset(bounds, pos.getY(), focusY);
            ProjectedPoint point = projectPoint(geometry, pos.getX() + 0.5F, pos.getY() + 0.5F + yOffset, pos.getZ() + 0.5F, areaX, areaY, areaW, areaH, yaw, pitch, panX, panY);
            projected.add(new ProjectedBlock(block, point.x, point.y, point.depth));
        }
        projected.sort((a, b) -> Float.compare(a.depth, b.depth));
        return projected;
    }

    public static ProjectedPoint projectPoint(SelectionBounds bounds, float worldX, float worldY, float worldZ, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch) {
        return projectPoint(bounds, worldX, worldY, worldZ, areaX, areaY, areaW, areaH, zoom, yaw, pitch, 0.0F, 0.0F);
    }

    public static ProjectedPoint projectPoint(SelectionBounds bounds, float worldX, float worldY, float worldZ, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, float panX, float panY) {
        return projectPoint(geometry(bounds, areaW, areaH, zoom), worldX, worldY, worldZ, areaX, areaY, areaW, areaH, yaw, pitch, panX, panY);
    }

    private static ProjectedPoint projectPoint(Geometry geometry, float worldX, float worldY, float worldZ, int areaX, int areaY, int areaW, int areaH, float yaw, float pitch, float panX, float panY) {
        float scale = geometry.scale;
        float centerX = areaX + areaW / 2.0F + panX;
        float centerY = areaY + areaH / 2.0F + panY;
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);
        float cosY = (float) Math.cos(yawRad);
        float sinY = (float) Math.sin(yawRad);
        float cosP = (float) Math.cos(pitchRad);
        float sinP = (float) Math.sin(pitchRad);
        float x = worldX - geometry.centerX;
        float y = worldY - geometry.centerY;
        float z = worldZ - geometry.centerZ;
        float rx = x * cosY + z * sinY;
        float rz = -x * sinY + z * cosY;
        float ry = y * cosP - rz * sinP;
        float depth = y * sinP + rz * cosP;
        return new ProjectedPoint(Math.round(centerX + rx * scale), Math.round(centerY - ry * scale), depth);
    }

    public static void render(GuiGraphics graphics, List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, int peeledLayers, String highlightedKey) {
        render(graphics, blocks, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, peeledLayers, highlightedKey, List.of());
    }

    public static void render(GuiGraphics graphics, List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, int peeledLayers, String highlightedKey, List<BoundsOverlay> overlays) {
        render(graphics, blocks, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, peeledLayers, highlightedKey, overlays, 0.0F, 0.0F);
    }

    public static void render(GuiGraphics graphics, List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, int peeledLayers, String highlightedKey, List<BoundsOverlay> overlays, float panX, float panY) {
        render(graphics, blocks, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, peeledLayers, highlightedKey, overlays, panX, panY, 1.0F);
    }

    public static void render(GuiGraphics graphics, List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, int peeledLayers, String highlightedKey, List<BoundsOverlay> overlays, float panX, float panY, float scissorScale) {
        if (peeledLayers <= 0) {
            renderGroups(graphics, List.of(new RenderGroup(blocks, blocks, 1.0F)), bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, highlightedKey, overlays, true, panX, panY, scissorScale);
            return;
        }
        Map<String, Integer> depths = shellDepths(blocks);
        int maxDepth = SelectionAlgorithms.maxDepth(depths);
        int peeledDepth = Math.max(0, Math.min(peeledLayers, maxDepth));
        List<SceneBlock> hidden = new ArrayList<>();
        List<SceneBlock> visible = new ArrayList<>();
        for (SceneBlock block : blocks) {
            if (depths.getOrDefault(block.block.pos, 0) < peeledDepth) {
                hidden.add(block);
            } else {
                visible.add(block);
            }
        }
        List<RenderGroup> groups = new ArrayList<>();
        if (!visible.isEmpty()) {
            groups.add(new RenderGroup(visible, visible, 1.0F));
        }
        if (!hidden.isEmpty()) {
            groups.add(new RenderGroup(hidden, blocks, NSMConfig.LAYER_TRANSPARENCY.get().floatValue()));
        }
        renderGroups(graphics, groups, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, highlightedKey, overlays, true, panX, panY, scissorScale);
    }

    public static void render(GuiGraphics graphics, List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, String highlightedKey, BlockAlpha alphaProvider, boolean scissor, List<BoundsOverlay> overlays) {
        renderAlphaGroups(graphics, blocks, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, highlightedKey, alphaProvider, shellDepths(blocks), overlays, scissor);
    }

    public static void renderLayered(GuiGraphics graphics, List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, String highlightedKey, Integer focusY, LayerAlpha alphaProvider, boolean fullOpaqueFaces, boolean scissor, List<BoundsOverlay> overlays, float panX, float panY) {
        renderLayered(graphics, blocks, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, highlightedKey, focusY, alphaProvider, fullOpaqueFaces, scissor, overlays, panX, panY, 1.0F);
    }

    public static void renderLayered(GuiGraphics graphics, List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, String highlightedKey, Integer focusY, LayerAlpha alphaProvider, boolean fullOpaqueFaces, boolean scissor, List<BoundsOverlay> overlays, float panX, float panY, float scissorScale) {
        YOffsetProvider yOffsets = y -> layeredOffset(bounds, y, focusY);
        Geometry geometry = layeredGeometry(bounds, areaW, areaH, zoom, focusY);
        List<RenderGroup> groups = layeredGroups(blocks, bounds, alphaProvider, fullOpaqueFaces);
        renderGroups(graphics, groups, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, highlightedKey, splitLayeredOverlays(overlays), scissor, panX, panY, geometry, yOffsets, scissorScale);
    }

    public static void renderPngNoted(GuiGraphics graphics, List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, BlockSelector notedSelector, List<BoundsOverlay> overlays) {
        List<SceneBlock> opaque = new ArrayList<>();
        List<SceneBlock> transparent = new ArrayList<>();
        for (SceneBlock block : blocks) {
            if (notedSelector.test(block)) {
                opaque.add(block);
            } else {
                transparent.add(block);
            }
        }
        List<RenderGroup> groups = new ArrayList<>();
        if (!opaque.isEmpty()) {
            groups.add(new RenderGroup(opaque, List.of(), 1.0F));
        }
        if (!transparent.isEmpty()) {
            groups.add(new RenderGroup(transparent, blocks, NSMConfig.LAYER_TRANSPARENCY.get().floatValue()));
        }
        renderGroups(graphics, groups, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, null, overlays, false);
    }

    public static void renderPngOnion(GuiGraphics graphics, List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, List<BoundsOverlay> overlays) {
        Map<String, Integer> depths = shellDepths(blocks);
        int maxDepth = SelectionAlgorithms.maxDepth(depths);
        List<RenderGroup> groups = new ArrayList<>();
        for (int depth = maxDepth; depth >= 0; depth--) {
            List<SceneBlock> layer = blocksAtDepth(blocks, depths, depth);
            if (layer.isEmpty()) {
                continue;
            }
            if (depth == maxDepth) {
                groups.add(new RenderGroup(layer, layer, 1.0F));
            } else {
                groups.add(new RenderGroup(layer, blocksAtLeastDepth(blocks, depths, depth), NSMConfig.LAYER_TRANSPARENCY.get().floatValue()));
            }
        }
        renderGroups(graphics, groups, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, null, overlays, false);
    }

    public static int pickRadius(SelectionBounds bounds, int areaW, int areaH, float zoom) {
        return Math.max(10, Math.round(scale(bounds, areaW, areaH, zoom) * 0.62F));
    }

    public static int pickRadiusLayered(SelectionBounds bounds, int areaW, int areaH, float zoom, Integer focusY) {
        return Math.max(10, Math.round(layeredGeometry(bounds, areaW, areaH, zoom, focusY).scale * 0.62F));
    }

    public static List<SceneBlock> pickableBlocks(List<SceneBlock> blocks, int peeledLayers) {
        if (peeledLayers <= 0) {
            return blocks;
        }
        Map<String, Integer> depths = shellDepths(blocks);
        int maxDepth = SelectionAlgorithms.maxDepth(depths);
        int peeledDepth = Math.max(0, Math.min(peeledLayers, maxDepth));
        List<SceneBlock> result = new ArrayList<>();
        for (SceneBlock block : blocks) {
            if (depths.getOrDefault(block.block.pos, 0) >= peeledDepth) {
                result.add(block);
            }
        }
        return result;
    }

    private static void renderAlphaGroups(GuiGraphics graphics, List<SceneBlock> blocks, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, String highlightedKey, BlockAlpha alphaProvider, Map<String, Integer> depths, List<BoundsOverlay> overlays, boolean scissor) {
        int maxDepth = SelectionAlgorithms.maxDepth(depths);
        List<SceneBlock> opaque = new ArrayList<>();
        List<SceneBlock> transparent = new ArrayList<>();
        for (SceneBlock block : blocks) {
            int depth = depths.getOrDefault(block.block.pos, 0);
            float alpha = Math.max(0.0F, Math.min(1.0F, alphaProvider.alpha(block, depth, maxDepth)));
            if (alpha >= 0.999F) {
                opaque.add(block);
            } else if (alpha > 0.01F) {
                transparent.add(block);
            }
        }
        List<RenderGroup> groups = new ArrayList<>();
        if (!opaque.isEmpty()) {
            groups.add(new RenderGroup(opaque, blocks, 1.0F));
        }
        if (!transparent.isEmpty()) {
            groups.add(new RenderGroup(transparent, blocks, NSMConfig.LAYER_TRANSPARENCY.get().floatValue()));
        }
        renderGroups(graphics, groups, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, highlightedKey, overlays, scissor);
    }

    private static void renderGroups(GuiGraphics graphics, List<RenderGroup> groups, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, String highlightedKey, List<BoundsOverlay> overlays, boolean scissor) {
        renderGroups(graphics, groups, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, highlightedKey, overlays, scissor, 0.0F, 0.0F);
    }

    private static void renderGroups(GuiGraphics graphics, List<RenderGroup> groups, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, String highlightedKey, List<BoundsOverlay> overlays, boolean scissor, float panX, float panY) {
        renderGroups(graphics, groups, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, highlightedKey, overlays, scissor, panX, panY, 1.0F);
    }

    private static void renderGroups(GuiGraphics graphics, List<RenderGroup> groups, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, String highlightedKey, List<BoundsOverlay> overlays, boolean scissor, float panX, float panY, float scissorScale) {
        renderGroups(graphics, groups, bounds, areaX, areaY, areaW, areaH, zoom, yaw, pitch, highlightedKey, overlays, scissor, panX, panY, geometry(bounds, areaW, areaH, zoom), ZERO_Y_OFFSET, scissorScale);
    }

    private static void renderGroups(GuiGraphics graphics, List<RenderGroup> groups, SelectionBounds bounds, int areaX, int areaY, int areaW, int areaH, float zoom, float yaw, float pitch, String highlightedKey, List<BoundsOverlay> overlays, boolean scissor, float panX, float panY, Geometry geometry, YOffsetProvider yOffsets, float scissorScale) {
        if (groups.isEmpty()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();

        graphics.flush();
        PoseStack pose = graphics.pose();
        boolean scissorEnabled = false;
        boolean posePushed = false;
        try {
            if (scissor) {
                graphics.enableScissor(scaledScissor(areaX, scissorScale), scaledScissor(areaY, scissorScale), scaledScissor(areaX + areaW, scissorScale), scaledScissor(areaY + areaH, scissorScale));
                scissorEnabled = true;
            }
            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setupGui3DDiffuseLighting(new Vector3f(0.4F, 1.0F, -0.6F), new Vector3f(-0.4F, 1.0F, 0.6F));
            pose.pushPose();
            posePushed = true;
            pose.translate(areaX + areaW / 2.0F + panX, areaY + areaH / 2.0F + panY, 460.0F);
            pose.scale(geometry.scale, -geometry.scale, geometry.scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            for (RenderGroup group : groups) {
                if (group.alpha >= 0.999F) {
                    CullingBlockView cullingView = new CullingBlockView(group.cullBlocks, minecraft);
                    for (SceneBlock block : group.renderBlocks) {
                        renderBlock(graphics, minecraft, pose, cullingView, geometry, highlightedKey, block, 1.0F, yOffsets.offset(block));
                    }
                }
            }
            graphics.flush();
            RenderSystem.depthMask(false);
            List<RenderItem> transparent = new ArrayList<>();
            for (RenderGroup group : groups) {
                if (group.alpha > 0.01F && group.alpha < 0.999F) {
                    CullingBlockView cullingView = new CullingBlockView(group.cullBlocks, minecraft);
                    for (SceneBlock block : group.renderBlocks) {
                        transparent.add(new RenderItem(block, cullingView, group.alpha));
                    }
                }
            }
            transparent.sort((a, b) -> Float.compare(projectDepth(b.block, geometry, yaw, pitch, yOffsets.offset(b.block)), projectDepth(a.block, geometry, yaw, pitch, yOffsets.offset(a.block))));
            for (RenderItem item : transparent) {
                renderBlock(graphics, minecraft, pose, item.cullingView, geometry, highlightedKey, item.block, item.alpha, yOffsets.offset(item.block));
            }
            graphics.flush();
            renderBoundsOverlays(graphics, pose, overlays, geometry, yOffsets);
            graphics.flush();
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.clear(256, Minecraft.ON_OSX);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            if (posePushed) {
                pose.popPose();
            }
            if (scissorEnabled) {
                graphics.disableScissor();
            }
        }
    }

    private static void renderBoundsOverlays(GuiGraphics graphics, PoseStack pose, List<BoundsOverlay> overlays, Geometry geometry, YOffsetProvider yOffsets) {
        if (overlays.isEmpty()) {
            return;
        }
        VertexConsumer consumer = graphics.bufferSource().getBuffer(GUI_OVERLAY_QUADS);
        PoseStack.Pose poseEntry = pose.last();
        float edgeHalfWidth = Math.max(0.012F, 1.8F / geometry.scale);
        for (BoundsOverlay overlay : overlays) {
            int color = colorWithMinimumAlpha(overlay.argb, 224);
            SelectionBounds boxBounds = overlay.bounds;
            float epsilon = 0.004F;
            float minYOffset = yOffsets.offsetY(boxBounds.minY());
            float maxYOffset = yOffsets.offsetY(boxBounds.maxY());
            float minX = boxBounds.minX() - geometry.centerX - epsilon;
            float minY = boxBounds.minY() + minYOffset - geometry.centerY - epsilon;
            float minZ = boxBounds.minZ() - geometry.centerZ - epsilon;
            float maxX = boxBounds.maxX() + 1.0F - geometry.centerX + epsilon;
            float maxY = boxBounds.maxY() + 1.0F + maxYOffset - geometry.centerY + epsilon;
            float maxZ = boxBounds.maxZ() + 1.0F - geometry.centerZ + epsilon;
            renderBoxEdges(consumer, poseEntry, minX, minY, minZ, maxX, maxY, maxZ, edgeHalfWidth, color);
        }
    }

    private static int colorWithMinimumAlpha(int argb, int minimumAlpha) {
        int alpha = Math.max((argb >>> 24) & 255, minimumAlpha);
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }

    private static void renderBoxEdges(VertexConsumer consumer, PoseStack.Pose pose, float minX, float minY, float minZ, float maxX, float maxY, float maxZ, float halfWidth, int color) {
        renderCuboid(consumer, pose, minX, minY - halfWidth, minZ - halfWidth, maxX, minY + halfWidth, minZ + halfWidth, color);
        renderCuboid(consumer, pose, minX, minY - halfWidth, maxZ - halfWidth, maxX, minY + halfWidth, maxZ + halfWidth, color);
        renderCuboid(consumer, pose, minX, maxY - halfWidth, minZ - halfWidth, maxX, maxY + halfWidth, minZ + halfWidth, color);
        renderCuboid(consumer, pose, minX, maxY - halfWidth, maxZ - halfWidth, maxX, maxY + halfWidth, maxZ + halfWidth, color);

        renderCuboid(consumer, pose, minX - halfWidth, minY, minZ - halfWidth, minX + halfWidth, maxY, minZ + halfWidth, color);
        renderCuboid(consumer, pose, minX - halfWidth, minY, maxZ - halfWidth, minX + halfWidth, maxY, maxZ + halfWidth, color);
        renderCuboid(consumer, pose, maxX - halfWidth, minY, minZ - halfWidth, maxX + halfWidth, maxY, minZ + halfWidth, color);
        renderCuboid(consumer, pose, maxX - halfWidth, minY, maxZ - halfWidth, maxX + halfWidth, maxY, maxZ + halfWidth, color);

        renderCuboid(consumer, pose, minX - halfWidth, minY - halfWidth, minZ, minX + halfWidth, minY + halfWidth, maxZ, color);
        renderCuboid(consumer, pose, minX - halfWidth, maxY - halfWidth, minZ, minX + halfWidth, maxY + halfWidth, maxZ, color);
        renderCuboid(consumer, pose, maxX - halfWidth, minY - halfWidth, minZ, maxX + halfWidth, minY + halfWidth, maxZ, color);
        renderCuboid(consumer, pose, maxX - halfWidth, maxY - halfWidth, minZ, maxX + halfWidth, maxY + halfWidth, maxZ, color);
    }

    private static void renderCuboid(VertexConsumer consumer, PoseStack.Pose pose, float minX, float minY, float minZ, float maxX, float maxY, float maxZ, int color) {
        addQuad(consumer, pose, minX, minY, minZ, maxX, minY, minZ, maxX, maxY, minZ, minX, maxY, minZ, color);
        addQuad(consumer, pose, minX, minY, maxZ, minX, maxY, maxZ, maxX, maxY, maxZ, maxX, minY, maxZ, color);
        addQuad(consumer, pose, minX, minY, minZ, minX, maxY, minZ, minX, maxY, maxZ, minX, minY, maxZ, color);
        addQuad(consumer, pose, maxX, minY, minZ, maxX, minY, maxZ, maxX, maxY, maxZ, maxX, maxY, minZ, color);
        addQuad(consumer, pose, minX, minY, minZ, minX, minY, maxZ, maxX, minY, maxZ, maxX, minY, minZ, color);
        addQuad(consumer, pose, minX, maxY, minZ, maxX, maxY, minZ, maxX, maxY, maxZ, minX, maxY, maxZ, color);
    }

    private static void addQuad(VertexConsumer consumer, PoseStack.Pose pose, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, int color) {
        addVertex(consumer, pose, ax, ay, az, color);
        addVertex(consumer, pose, bx, by, bz, color);
        addVertex(consumer, pose, cx, cy, cz, color);
        addVertex(consumer, pose, dx, dy, dz, color);
    }

    private static void addVertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, int color) {
        consumer.vertex(pose.pose(), x, y, z)
                .color((color >> 16) & 255, (color >> 8) & 255, color & 255, (color >>> 24) & 255)
                .endVertex();
    }

    private static void renderBlock(GuiGraphics graphics, Minecraft minecraft, PoseStack pose, CullingBlockView cullingView, Geometry geometry, String highlightedKey, SceneBlock block, float alpha, float yOffset) {
        BlockState state = block.block.blockState();
        boolean renderBlockEntityPreview = shouldRenderBlockEntityPreview(block);
        if (state.getRenderShape() == RenderShape.INVISIBLE && !renderBlockEntityPreview) {
            return;
        }
        pose.pushPose();
        BlockPos pos = block.block.blockPos();
        pose.translate(pos.getX() - geometry.centerX, pos.getY() + yOffset - geometry.centerY, pos.getZ() - geometry.centerZ);
        BlockRenderDispatcher dispatcher = minecraft.getBlockRenderer();
        if (state.getRenderShape() == RenderShape.MODEL) {
            var model = dispatcher.getBlockModel(state);
            for (RenderType chunkRenderType : model.getRenderTypes(state, RandomSource.create(42L), ModelData.EMPTY)) {
                RenderType bufferType = guiBlockRenderType(chunkRenderType, alpha < 0.999F);
                VertexConsumer consumer = graphics.bufferSource().getBuffer(bufferType);
                if (alpha < 0.999F) {
                    consumer = new AlphaVertexConsumer(consumer, Math.round(alpha * 255.0F));
                }
                dispatcher.renderBatched(state, pos, cullingView, pose, consumer, true, RandomSource.create(42L), ModelData.EMPTY, chunkRenderType);
            }
        } else if (state.getRenderShape() != RenderShape.INVISIBLE && !renderBlockEntityPreview) {
            RenderType bufferType = alpha < 0.999F ? GUI_BLOCK_TRANSLUCENT : (pngActive() ? GUI_BLOCK_CUTOUT : null);
            MultiBufferSource source = alpha < 0.999F ? renderType -> new AlphaVertexConsumer(graphics.bufferSource().getBuffer(GUI_BLOCK_TRANSLUCENT), Math.round(alpha * 255.0F)) : graphics.bufferSource();
            dispatcher.renderSingleBlock(state, pose, source, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, bufferType);
        }
        if (renderBlockEntityPreview) {
            BlockEntity blockEntity = cullingView.getBlockEntity(pos);
            if (blockEntity == null) {
                blockEntity = createPreviewBlockEntity(state, pos, previewBlockEntityLevel(minecraft.level));
            }
            renderBlockEntity(graphics, minecraft, pose, blockEntity, alpha);
        }
        pose.popPose();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void renderBlockEntity(GuiGraphics graphics, Minecraft minecraft, PoseStack pose, BlockEntity blockEntity, float alpha) {
        if (blockEntity == null) {
            return;
        }
        try {
            BlockEntityRenderer<BlockEntity> renderer = (BlockEntityRenderer) minecraft.getBlockEntityRenderDispatcher().getRenderer(blockEntity);
            if (renderer == null) {
                return;
            }
            MultiBufferSource source = blockEntityBufferSource(graphics, alpha);
            renderer.render(blockEntity, 0.0F, pose, source, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        } catch (RuntimeException ignored) {
        }
    }

    private static MultiBufferSource blockEntityBufferSource(GuiGraphics graphics, float alpha) {
        if (alpha < 0.999F) {
            int alphaByte = Math.round(alpha * 255.0F);
            return renderType -> new AlphaVertexConsumer(graphics.bufferSource().getBuffer(blockEntityRenderType(renderType, true)), alphaByte);
        }
        return renderType -> graphics.bufferSource().getBuffer(blockEntityRenderType(renderType, false));
    }

    private static RenderType blockEntityRenderType(RenderType renderType, boolean translucent) {
        if (!translucent) {
            if (!RenderType.chunkBufferLayers().contains(renderType)) {
                return renderType;
            }
            return guiBlockRenderType(renderType, false);
        }
        if (RenderType.chunkBufferLayers().contains(renderType)) {
            return GUI_BLOCK_TRANSLUCENT;
        }
        ResourceLocation texture = renderTypeTexture(renderType);
        return texture == null ? renderType : GuiRenderTypes.guiEntityTranslucent(texture);
    }

    private static ResourceLocation renderTypeTexture(RenderType renderType) {
        String text = renderType.toString();
        int start = text.indexOf("Optional[");
        if (start < 0) {
            return null;
        }
        start += "Optional[".length();
        int end = text.indexOf(']', start);
        if (end <= start) {
            return null;
        }
        return ResourceLocation.tryParse(text.substring(start, end));
    }

    private static RenderType guiBlockRenderType(RenderType chunkRenderType, boolean translucent) {
        if (translucent || chunkRenderType == RenderType.translucent()) {
            return GUI_BLOCK_TRANSLUCENT;
        }
        if (!pngActive()) {
            return RenderTypeHelper.getEntityRenderType(chunkRenderType, true);
        }
        return GUI_BLOCK_CUTOUT;
    }

    private static boolean pngActive() {
        return ACTIVE_RENDER_TARGET.get() != null;
    }

    private static boolean shouldRenderBlockEntityPreview(SceneBlock block) {
        return block.block.blockState().getBlock() instanceof EntityBlock;
    }

    private static float projectDepth(SceneBlock block, Geometry geometry, float yaw, float pitch, float yOffset) {
        BlockPos pos = block.block.blockPos();
        float x = pos.getX() + 0.5F - geometry.centerX;
        float y = pos.getY() + 0.5F + yOffset - geometry.centerY;
        float z = pos.getZ() + 0.5F - geometry.centerZ;
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);
        float rz = -x * (float) Math.sin(yawRad) + z * (float) Math.cos(yawRad);
        return y * (float) Math.sin(pitchRad) + rz * (float) Math.cos(pitchRad);
    }

    private record AlphaVertexConsumer(VertexConsumer delegate, int alpha) implements VertexConsumer {
        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            delegate.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            delegate.color(red, green, blue, this.alpha);
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            delegate.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            delegate.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            delegate.uv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            delegate.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            delegate.endVertex();
        }

        @Override
        public void defaultColor(int red, int green, int blue, int alpha) {
            delegate.defaultColor(red, green, blue, this.alpha);
        }

        @Override
        public void unsetDefaultColor() {
            delegate.unsetDefaultColor();
        }
    }

    private static float scale(SelectionBounds bounds, int areaW, int areaH, float zoom) {
        return scaleForLargest(Math.max(bounds.sizeX(), Math.max(bounds.sizeY(), bounds.sizeZ())), areaW, areaH, zoom);
    }

    private static float scaleForLargest(float largest, int areaW, int areaH, float zoom) {
        float base = Math.min(areaW, areaH) / Math.max(2.0F, largest + 2.0F);
        return Math.max(0.001F, base * zoom);
    }

    private static int scaledScissor(int value, float scale) {
        return Math.round(value * scale);
    }

    private static Geometry geometry(SelectionBounds bounds, int areaW, int areaH, float zoom) {
        return new Geometry(
                (bounds.minX() + bounds.maxX() + 1) / 2.0F,
                (bounds.minY() + bounds.maxY() + 1) / 2.0F,
                (bounds.minZ() + bounds.maxZ() + 1) / 2.0F,
                scale(bounds, areaW, areaH, zoom));
    }

    private static Geometry layeredGeometry(SelectionBounds bounds, int areaW, int areaH, float zoom, Integer focusY) {
        float minY = bounds.minY() + layeredOffset(bounds, bounds.minY(), focusY);
        float maxY = bounds.maxY() + 1.0F + layeredOffset(bounds, bounds.maxY(), focusY);
        float largest = Math.max(bounds.sizeX(), Math.max(maxY - minY, bounds.sizeZ()));
        return new Geometry(
                (bounds.minX() + bounds.maxX() + 1) / 2.0F,
                (minY + maxY) / 2.0F,
                (bounds.minZ() + bounds.maxZ() + 1) / 2.0F,
                scaleForLargest(largest, areaW, areaH, zoom));
    }

    private static float layeredOffset(SelectionBounds bounds, int y, Integer focusY) {
        float offset = (y - bounds.minY()) * NSMConfig.LAYER_MODE_GAP.get().floatValue();
        if (focusY != null) {
            if (y > focusY) {
                offset += NSMConfig.LAYER_MODE_FOCUS_SHIFT.get().floatValue();
            } else if (y < focusY) {
                offset -= NSMConfig.LAYER_MODE_FOCUS_SHIFT.get().floatValue();
            }
        }
        return offset;
    }

    private static List<RenderGroup> layeredGroups(List<SceneBlock> blocks, SelectionBounds bounds, LayerAlpha alphaProvider, boolean fullOpaqueFaces) {
        Map<Integer, List<SceneBlock>> layers = new LinkedHashMap<>();
        for (int y = bounds.minY(); y <= bounds.maxY(); y++) {
            layers.put(y, new ArrayList<>());
        }
        for (SceneBlock block : blocks) {
            layers.computeIfAbsent(block.block.blockPos().getY(), ignored -> new ArrayList<>()).add(block);
        }
        List<RenderGroup> groups = new ArrayList<>();
        for (Map.Entry<Integer, List<SceneBlock>> entry : layers.entrySet()) {
            List<SceneBlock> layer = entry.getValue();
            if (layer.isEmpty()) {
                continue;
            }
            List<SceneBlock> opaque = new ArrayList<>();
            List<SceneBlock> transparent = new ArrayList<>();
            float transparentAlpha = NSMConfig.LAYER_TRANSPARENCY.get().floatValue();
            for (SceneBlock block : layer) {
                float alpha = Math.max(0.0F, Math.min(1.0F, alphaProvider.alpha(block, entry.getKey())));
                if (alpha >= 0.999F) {
                    opaque.add(block);
                } else if (alpha > 0.01F) {
                    transparent.add(block);
                    transparentAlpha = alpha;
                }
            }
            if (!opaque.isEmpty()) {
                Collection<SceneBlock> cullBlocks = fullOpaqueFaces && opaque.size() != layer.size() ? List.of() : layer;
                groups.add(new RenderGroup(opaque, cullBlocks, 1.0F));
            }
            if (!transparent.isEmpty()) {
                groups.add(new RenderGroup(transparent, layer, transparentAlpha));
            }
        }
        return groups;
    }

    private static List<BoundsOverlay> splitLayeredOverlays(List<BoundsOverlay> overlays) {
        if (overlays.isEmpty()) {
            return overlays;
        }
        List<BoundsOverlay> result = new ArrayList<>();
        for (BoundsOverlay overlay : overlays) {
            SelectionBounds bounds = overlay.bounds;
            for (int y = bounds.minY(); y <= bounds.maxY(); y++) {
                result.add(new BoundsOverlay(new SelectionBounds(bounds.minX(), y, bounds.minZ(), bounds.maxX(), y, bounds.maxZ()), overlay.argb));
            }
        }
        return result;
    }

    private static Map<String, Integer> shellDepths(List<SceneBlock> blocks) {
        List<SavedBlock> saved = new ArrayList<>();
        for (SceneBlock block : blocks) {
            saved.add(block.block);
        }
        return SelectionAlgorithms.shellDepths(saved);
    }

    private static List<SceneBlock> blocksAtDepth(List<SceneBlock> blocks, Map<String, Integer> depths, int wantedDepth) {
        List<SceneBlock> result = new ArrayList<>();
        for (SceneBlock block : blocks) {
            if (depths.getOrDefault(block.block.pos, 0) == wantedDepth) {
                result.add(block);
            }
        }
        return result;
    }

    private static List<SceneBlock> blocksAtLeastDepth(List<SceneBlock> blocks, Map<String, Integer> depths, int minimumDepth) {
        List<SceneBlock> result = new ArrayList<>();
        for (SceneBlock block : blocks) {
            if (depths.getOrDefault(block.block.pos, 0) >= minimumDepth) {
                result.add(block);
            }
        }
        return result;
    }

    private static BlockEntity createPreviewBlockEntity(BlockState state, BlockPos pos, Level level) {
        if (!(state.getBlock() instanceof EntityBlock entityBlock)) {
            return null;
        }
        try {
            BlockEntity blockEntity = entityBlock.newBlockEntity(pos, state);
            if (blockEntity != null) {
                if (level != null) {
                    blockEntity.setLevel(level);
                }
                markVirtual(blockEntity);
            }
            return blockEntity;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static void markVirtual(BlockEntity blockEntity) {
        try {
            blockEntity.getClass().getMethod("markVirtual").invoke(blockEntity);
        } catch (ReflectiveOperationException | SecurityException ignored) {
        }
    }

    private static Level previewBlockEntityLevel(Level realLevel) {
        if (realLevel == null) {
            return null;
        }
        if (cachedNonVisualizationSource == realLevel) {
            return cachedNonVisualizationLevel;
        }
        Level previewLevel = null;
        if (!nonVisualizationLevelUnavailable) {
            try {
                Class<?> wrapperClass = Class.forName("com.simibubi.create.content.contraptions.wrench.NonVisualizationLevel");
                Object wrapper = wrapperClass.getConstructor(Level.class).newInstance(realLevel);
                if (wrapper instanceof Level level) {
                    previewLevel = level;
                }
            } catch (ClassNotFoundException ignored) {
                nonVisualizationLevelUnavailable = true;
            } catch (ReflectiveOperationException | LinkageError | SecurityException ignored) {
            }
        }
        cachedNonVisualizationSource = realLevel;
        cachedNonVisualizationLevel = previewLevel == null ? realLevel : previewLevel;
        return cachedNonVisualizationLevel;
    }

    private record RenderGroup(List<SceneBlock> renderBlocks, Collection<SceneBlock> cullBlocks, float alpha) {
    }

    private record RenderItem(SceneBlock block, CullingBlockView cullingView, float alpha) {
    }

    private record Geometry(float centerX, float centerY, float centerZ, float scale) {
    }

    @FunctionalInterface
    private interface YOffsetProvider {
        float offsetY(int y);

        default float offset(SceneBlock block) {
            return offsetY(block.block.blockPos().getY());
        }
    }

    private static final class CullingBlockView implements BlockAndTintGetter {
        private final Map<BlockPos, BlockState> states = new LinkedHashMap<>();
        private final Map<BlockPos, BlockEntity> blockEntities = new LinkedHashMap<>();
        private final Minecraft minecraft;

        private CullingBlockView(Collection<SceneBlock> blocks, Minecraft minecraft) {
            this.minecraft = minecraft;
            Level blockEntityLevel = previewBlockEntityLevel(minecraft.level);
            for (SceneBlock block : blocks) {
                BlockPos pos = PositionKey.parse(block.block.pos);
                BlockState state = block.block.blockState();
                states.put(pos, state);
                if (shouldRenderBlockEntityPreview(block)) {
                    BlockEntity blockEntity = createPreviewBlockEntity(state, pos, blockEntityLevel);
                    if (blockEntity != null) {
                        blockEntities.put(pos, blockEntity);
                    }
                }
            }
        }

        @Override
        public float getShade(Direction direction, boolean shade) {
            return minecraft.level == null ? 1.0F : minecraft.level.getShade(direction, shade);
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return minecraft.level == null ? null : minecraft.level.getLightEngine();
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return minecraft.level == null ? 0xFFFFFFFF : minecraft.level.getBlockTint(pos, resolver);
        }

        @Override
        public int getBrightness(LightLayer lightLayer, BlockPos pos) {
            return 15;
        }

        @Override
        public int getRawBrightness(BlockPos pos, int amount) {
            return 15;
        }

        @Override
        public boolean canSeeSky(BlockPos pos) {
            return true;
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return blockEntities.get(pos);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return states.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return minecraft.level == null ? 384 : minecraft.level.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return minecraft.level == null ? -64 : minecraft.level.getMinBuildHeight();
        }
    }

    public record SceneBlock(SavedBlock block, MainSelection owner) {
    }

    public record ProjectedBlock(SceneBlock sceneBlock, int x, int y, float depth) {
    }

    public record ProjectedPoint(int x, int y, float depth) {
    }

    public record BoundsOverlay(SelectionBounds bounds, int argb) {
    }

    @FunctionalInterface
    public interface BlockAlpha {
        float alpha(SceneBlock block, int depth, int maxDepth);
    }

    @FunctionalInterface
    public interface BlockSelector {
        boolean test(SceneBlock block);
    }

    @FunctionalInterface
    public interface LayerAlpha {
        float alpha(SceneBlock block, int layerY);
    }
}
