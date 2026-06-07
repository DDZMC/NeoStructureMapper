package com.neostructuremapper.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.neostructuremapper.NSMConfig;
import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.data.BlockAnnotation;
import com.neostructuremapper.data.GraffitiStroke;
import com.neostructuremapper.data.InventoryEntry;
import com.neostructuremapper.data.MainSelection;
import com.neostructuremapper.data.RichTextDocument;
import com.neostructuremapper.data.SelectionBounds;
import com.neostructuremapper.data.SelectionDatabase;
import com.neostructuremapper.data.SelectionStorage;
import com.neostructuremapper.data.SubSelection;
import com.neostructuremapper.export.EssExporter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.ForgeHooksClient;
import org.joml.Matrix4f;

public final class ClientPngExporter {
    private static final float FIXED_ISOMETRIC_YAW = 45.0F;
    private static final float FIXED_ISOMETRIC_PITCH = 35.264F;
    private static final float PNG_TEXT_SCALE = 2.0F;
    private static final int INFO_WIDTH = 760;
    private static final int INFO_MARGIN = 18;
    private static final int TEXT_LINE_STEP = 24;
    private static final float CALLOUT_MAX_SCALE = 1.35F;
    private static final float CALLOUT_MIN_SCALE = 0.75F;
    private static final float CALLOUT_TARGET_HEIGHT_RATIO = 0.95F;
    private static final int CALLOUT_BOX_X_PADDING = 60;
    private static final int CALLOUT_BOX_X_OFFSET = 18;
    private static final int CALLOUT_BOX_OUTER_MARGIN = 24;
    private static final int CALLOUT_TEXT_X_OFFSET = 36;
    private static final int CALLOUT_GAP = 18;
    private static final int CALLOUT_MAX_INVENTORY_COLUMNS = 8;
    private static final int CALLOUT_INVENTORY_SLOT_STEP = 38;
    private static final int NOTE_CANVAS_BOTTOM_PADDING = 8;
    private static final int NOTE_CANVAS_RESOLUTION = 2;
    private static final int NOTE_CANVAS_LOGICAL_WIDTH = 255;
    private static final int NOTE_CANVAS_LOGICAL_HEIGHT = 284;
    private static final int NOTE_CANVAS_SOURCE_WIDTH = NOTE_CANVAS_LOGICAL_WIDTH * NOTE_CANVAS_RESOLUTION;
    private static final int NOTE_CANVAS_SOURCE_HEIGHT = NOTE_CANVAS_LOGICAL_HEIGHT * NOTE_CANVAS_RESOLUTION;
    private static final int NOTE_CANVAS_PADDING = 8;

    private ClientPngExporter() {
    }

    public static Path export(MainSelection selection, SelectionDatabase context, boolean portable, float yaw, float pitch, int peeledLayers, boolean layerMode) throws IOException {
        Minecraft minecraft = Minecraft.getInstance();
        List<ClientSceneRenderer.SceneBlock> blocks = ClientSceneRenderer.collect(selection, context, portable);
        SelectionBounds bounds = ClientSceneRenderer.bounds(blocks, selection.bounds);
        List<AnnotationBox> annotationBoxes = NSMConfig.PNG_SHOW_ANNOTATIONS.get()
                ? annotationBoxes(blocks, NSMConfig.PNG_SHOW_BLOCK_CONTENTS.get())
                : List.of();
        float exportYaw = NSMConfig.PNG_VIEW_MODE.get() == NSMConfig.PngViewMode.FIXED ? FIXED_ISOMETRIC_YAW : yaw;
        float exportPitch = NSMConfig.PNG_VIEW_MODE.get() == NSMConfig.PngViewMode.FIXED ? FIXED_ISOMETRIC_PITCH : pitch;
        boolean hasCallouts = !annotationBoxes.isEmpty();
        int modelWidth = Math.max(INFO_WIDTH + (hasCallouts ? 180 : 80), (bounds.sizeX() + bounds.sizeZ()) * (hasCallouts ? 52 : 42) + (hasCallouts ? 360 : 260));
        int modelAreaHeight = Math.max(hasCallouts ? 560 : 396, bounds.sizeY() * (hasCallouts ? 72 : 58) + (bounds.sizeX() + bounds.sizeZ()) * (hasCallouts ? 28 : 22) + (hasCallouts ? 140 : 96));
        int infoHeight = exportInfoHeight(selection);
        int modelY = infoHeight + 48;
        CalloutLayout calloutLayout = calloutLayout(minecraft, annotationBoxes, Math.max(220, Math.round(modelAreaHeight * CALLOUT_TARGET_HEIGHT_RATIO)));
        int width = calloutLayout.leftWidth + modelWidth + calloutLayout.rightWidth;
        int height = Math.max(modelY + modelAreaHeight + 44, modelY + calloutLayout.totalHeight + 44);

        Path directory = SelectionStorage.exportDirectory();
        Files.createDirectories(directory);
        Path path = EssExporter.uniquePath(directory, EssExporter.baseName(selection), ".png");

        RenderTarget mainTarget = minecraft.getMainRenderTarget();
        TextureTarget target = new TextureTarget(width, height, true, Minecraft.ON_OSX);
        boolean projectionBackedUp = false;
        PoseStack modelView = RenderSystem.getModelViewStack();
        boolean modelViewPushed = false;
        try {
            if (layerMode) {
                target.setClearColor(0.86F, 0.93F, 0.98F, 1.0F);
            } else {
                target.setClearColor(0.93F, 0.87F, 0.74F, 1.0F);
            }
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            RenderSystem.backupProjectionMatrix();
            projectionBackedUp = true;
            float farPlane = ForgeHooksClient.getGuiFarPlane();
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0F, width, height, 0.0F, 1000.0F, farPlane), VertexSorting.ORTHOGRAPHIC_Z);
            modelView.pushPose();
            modelViewPushed = true;
            modelView.setIdentity();
            // 1.20.1 GameRenderer uses 1000 as the GUI near-plane baseline.
            modelView.translate(0.0F, 0.0F, 1000.0F - farPlane);
            RenderSystem.applyModelViewMatrix();
            Lighting.setupFor3DItems();
            RenderSystem.viewport(0, 0, width, height);
            GuiGraphics graphics = new GuiGraphics(minecraft, minecraft.renderBuffers().bufferSource());
            int modelX = calloutLayout.leftWidth + 40;
            int modelW = modelWidth - 80;
            int modelH = modelAreaHeight;
            ClientSceneRenderer.withRenderTarget(target, () -> {
                drawBlueprintBackground(graphics, width, height, layerMode);
                drawExportInfo(graphics, selection, modelX, 24, layerMode);
                drawModel(graphics, selection, blocks, bounds, modelX, modelY, modelW, modelH, exportYaw, exportPitch, peeledLayers, layerMode);
                drawCallouts(graphics, selection, blocks, bounds, calloutLayout, modelX, modelY, modelW, modelH, exportYaw, exportPitch, layerMode);
                drawScaledString(graphics, NeoStructureMapper.MOD_NAME, width - scaledStringWidth(minecraft, NeoStructureMapper.MOD_NAME) - 34, height - 44, watermarkColor(layerMode));
                graphics.flush();
            });
            try (NativeImage image = Screenshot.takeScreenshot(target)) {
                image.writeToFile(path);
            }
        } finally {
            if (modelViewPushed) {
                modelView.popPose();
                RenderSystem.applyModelViewMatrix();
            }
            if (projectionBackedUp) {
                RenderSystem.restoreProjectionMatrix();
            }
            target.destroyBuffers();
            mainTarget.bindWrite(true);
            RenderSystem.viewport(0, 0, minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight());
        }
        return path;
    }

    private static void drawBlueprintBackground(GuiGraphics graphics, int width, int height, boolean layerMode) {
        guiFill(graphics, 0, 0, width, height, layerMode ? 0xFFDCEEFF : 0xFFEADDBF);
        int gridColor = layerMode ? 0x33588FB2 : 0x22A98755;
        for (int x = 0; x < width; x += 24) {
            guiVLine(graphics, x, 0, height, gridColor);
        }
        for (int y = 0; y < height; y += 24) {
            guiHLine(graphics, 0, width, y, gridColor);
        }
    }

    private static void drawModel(GuiGraphics graphics, MainSelection selection, List<ClientSceneRenderer.SceneBlock> blocks, SelectionBounds bounds, int x, int y, int w, int h, float yaw, float pitch, int peeledLayers, boolean layerMode) {
        guiFill(graphics, x, y, x + w, y + h, layerMode ? 0xDDEAF6FF : 0xDDF9EED3);
        guiOutline(graphics, x, y, w, h, layerMode ? 0xFF3D6F99 : 0xFF7B5A2E);
        NSMConfig.PngMode mode = NSMConfig.PNG_MODE.get();
        List<ClientSceneRenderer.BoundsOverlay> overlays = boundsOverlays(selection);
        if (layerMode) {
            drawLayeredModel(graphics, blocks, bounds, x, y, w, h, yaw, pitch, mode, overlays);
            return;
        }
        if (mode == NSMConfig.PngMode.ONION) {
            ClientSceneRenderer.renderPngOnion(graphics, blocks, bounds, x + 6, y + 6, w - 12, h - 12, 1.0F, yaw, pitch, overlays);
            return;
        }
        if (mode == NSMConfig.PngMode.NOTED) {
            ClientSceneRenderer.renderPngNoted(graphics, blocks, bounds, x + 6, y + 6, w - 12, h - 12, 1.0F, yaw, pitch, block -> hasNote(block.owner(), block.block().pos), overlays);
            return;
        }
        ClientSceneRenderer.render(graphics, blocks, bounds, x + 6, y + 6, w - 12, h - 12, 1.0F, yaw, pitch, null, (block, depth, deepest) -> 1.0F, false, overlays);
    }

    private static void drawLayeredModel(GuiGraphics graphics, List<ClientSceneRenderer.SceneBlock> blocks, SelectionBounds bounds, int x, int y, int w, int h, float yaw, float pitch, NSMConfig.PngMode mode, List<ClientSceneRenderer.BoundsOverlay> overlays) {
        float transparentAlpha = NSMConfig.LAYER_TRANSPARENCY.get().floatValue();
        if (mode == NSMConfig.PngMode.ONION) {
            Set<Integer> notedLayers = notedLayers(blocks);
            ClientSceneRenderer.renderLayered(graphics, blocks, bounds, x + 6, y + 6, w - 12, h - 12, 1.0F, yaw, pitch, null, null, (block, layerY) -> notedLayers.contains(layerY) ? 1.0F : transparentAlpha, false, false, overlays, 0.0F, 0.0F);
            return;
        }
        if (mode == NSMConfig.PngMode.NOTED) {
            ClientSceneRenderer.renderLayered(graphics, blocks, bounds, x + 6, y + 6, w - 12, h - 12, 1.0F, yaw, pitch, null, null, (block, layerY) -> hasNote(block.owner(), block.block().pos) ? 1.0F : transparentAlpha, true, false, overlays, 0.0F, 0.0F);
            return;
        }
        ClientSceneRenderer.renderLayered(graphics, blocks, bounds, x + 6, y + 6, w - 12, h - 12, 1.0F, yaw, pitch, null, null, (block, layerY) -> 1.0F, false, false, overlays, 0.0F, 0.0F);
    }

    private static void drawExportInfo(GuiGraphics graphics, MainSelection selection, int x, int y, boolean layerMode) {
        Minecraft minecraft = Minecraft.getInstance();
        int height = exportInfoHeight(selection);
        guiFill(graphics, x, y, x + INFO_WIDTH, y + height, panelFill(layerMode));
        guiOutline(graphics, x, y, INFO_WIDTH, height, outlineColor(layerMode));
        drawScaledString(graphics, tr("gui.neostructuremapper.title_with_id", selection.displayComponent(), selection.id), x + INFO_MARGIN, y + 18, textColor(layerMode));
        int lineY = y + 18 + TEXT_LINE_STEP;
        for (SubSelection subSelection : selection.subSelections) {
            drawScaledString(graphics, tr("gui.neostructuremapper.title_with_id", subSelection.displayComponent(), subSelection.id), x + INFO_MARGIN, lineY, subSelection.colorArgb);
            lineY += TEXT_LINE_STEP;
        }
        drawScaledString(graphics, tr("png.neostructuremapper.export_mode", exportModeName(layerMode)), x + INFO_MARGIN, lineY, textColor(layerMode));
        lineY += TEXT_LINE_STEP;
        drawScaledString(graphics, tr("png.neostructuremapper.export_time", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))), x + INFO_MARGIN, lineY, textColor(layerMode));
        lineY += TEXT_LINE_STEP;
        if (minecraft.player != null) {
            String label = tr("png.neostructuremapper.exporter_label");
            int avatarSize = scaledLineHeight(minecraft);
            int labelX = x + INFO_MARGIN;
            int avatarX = labelX + scaledStringWidth(minecraft, label) + 6;
            int nameX = avatarX + avatarSize + 6;
            drawScaledString(graphics, label, labelX, lineY, textColor(layerMode));
            PlayerFaceRenderer.draw(graphics, minecraft.player.getSkinTextureLocation(), avatarX, lineY, avatarSize);
            drawScaledString(graphics, minecraft.player.getGameProfile().getName(), nameX, lineY, textColor(layerMode));
        }
    }

    private static int exportInfoHeight(MainSelection selection) {
        return 38 + (4 + selection.subSelections.size()) * TEXT_LINE_STEP;
    }

    private static String exportModeName(boolean layerMode) {
        String modeKey = "png.neostructuremapper.mode." + NSMConfig.PNG_MODE.get().name().toLowerCase(Locale.ROOT);
        String modeName = tr(modeKey);
        return layerMode ? tr("png.neostructuremapper.mode.layered", modeName) : modeName;
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    private static void guiFill(GuiGraphics graphics, int x1, int y1, int x2, int y2, int color) {
        graphics.fill(RenderType.guiOverlay(), x1, y1, x2, y2, color);
    }

    private static void guiHLine(GuiGraphics graphics, int x1, int x2, int y, int color) {
        graphics.hLine(RenderType.guiOverlay(), x1, x2, y, color);
    }

    private static void guiVLine(GuiGraphics graphics, int x, int y1, int y2, int color) {
        graphics.vLine(RenderType.guiOverlay(), x, y1, y2, color);
    }

    private static void guiOutline(GuiGraphics graphics, int x, int y, int w, int h, int color) {
        guiFill(graphics, x, y, x + w, y + 1, color);
        guiFill(graphics, x, y + h - 1, x + w, y + h, color);
        guiFill(graphics, x, y + 1, x + 1, y + h - 1, color);
        guiFill(graphics, x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    private static void drawScaledString(GuiGraphics graphics, String text, int x, int y, int color) {
        Minecraft minecraft = Minecraft.getInstance();
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().scale(PNG_TEXT_SCALE, PNG_TEXT_SCALE, 1.0F);
        graphics.drawString(minecraft.font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private static int scaledStringWidth(Minecraft minecraft, String text) {
        return Math.round(minecraft.font.width(text) * PNG_TEXT_SCALE);
    }

    private static int scaledLineHeight(Minecraft minecraft) {
        return Math.round(minecraft.font.lineHeight * PNG_TEXT_SCALE);
    }

    private static void drawCallouts(GuiGraphics graphics, MainSelection selection, List<ClientSceneRenderer.SceneBlock> blocks, SelectionBounds bounds, CalloutLayout calloutLayout, int modelX, int modelY, int modelW, int modelH, float yaw, float pitch, boolean layerMode) {
        Map<String, ClientSceneRenderer.ProjectedBlock> projected = new HashMap<>();
        List<ClientSceneRenderer.ProjectedBlock> projectedBlocks = layerMode
                ? ClientSceneRenderer.projectLayered(blocks, bounds, modelX + 6, modelY + 6, modelW - 12, modelH - 12, 1.0F, yaw, pitch, 0.0F, 0.0F, null)
                : ClientSceneRenderer.project(blocks, bounds, modelX + 6, modelY + 6, modelW - 12, modelH - 12, 1.0F, yaw, pitch);
        for (ClientSceneRenderer.ProjectedBlock block : projectedBlocks) {
            projected.put(block.sceneBlock().block().pos, block);
        }
        int rightAreaX = modelX + modelW + 40;
        drawCalloutColumn(graphics, projected, calloutLayout.left, calloutLayout, Side.LEFT, 0, modelY, modelH, layerMode);
        drawCalloutColumn(graphics, projected, calloutLayout.right, calloutLayout, Side.RIGHT, rightAreaX, modelY, modelH, layerMode);
    }

    private static void drawCalloutColumn(GuiGraphics graphics, Map<String, ClientSceneRenderer.ProjectedBlock> projected, CalloutColumn column, CalloutLayout calloutLayout, Side side, int areaX, int modelY, int modelH, boolean layerMode) {
        if (column.layouts.isEmpty()) {
            return;
        }
        int y = modelY + Math.max(0, (modelH - column.height) / 2);
        int boxLeft = side == Side.LEFT
                ? calloutLayout.leftWidth - CALLOUT_BOX_OUTER_MARGIN - calloutLayout.boxWidth
                : areaX + CALLOUT_BOX_X_OFFSET;
        for (AnnotationLayout layout : column.layouts) {
            AnnotationBox box = layout.box;
            BlockAnnotation annotation = box.owner.annotations.get(box.posKey);
            NoteLayout noteLayout = layout.note;
            int textLeft = boxLeft + CALLOUT_TEXT_X_OFFSET - CALLOUT_BOX_X_OFFSET;
            ClientSceneRenderer.ProjectedBlock point = projected.get(box.posKey);
            if (point != null) {
                int edgeX = side == Side.LEFT ? boxLeft + calloutLayout.boxWidth : boxLeft;
                drawLine(graphics, point.x(), point.y(), edgeX, y + 18, connectorColor(layerMode));
            }
            guiFill(graphics, boxLeft, y, boxLeft + calloutLayout.boxWidth, y + layout.boxHeight, calloutFill(layerMode));
            guiOutline(graphics, boxLeft, y, calloutLayout.boxWidth, layout.boxHeight, outlineColor(layerMode));
            int textY = y + 12;
            if (!box.inventory.isEmpty()) {
                drawInventoryIcons(graphics, box.inventory, textLeft, textY, NSMConfig.PNG_CONTENT_ITEMS.get(), calloutLayout.inventoryColumns, layerMode);
                textY += layout.inventoryRows + 2;
                guiHLine(graphics, textLeft, textLeft + calloutLayout.contentWidth, textY, separatorColor(layerMode));
                textY += 8;
            }
            if (annotation != null && noteLayout.areaHeight > 0) {
                guiFill(graphics, textLeft, textY, textLeft + calloutLayout.noteWidth, textY + noteLayout.areaHeight, 0x22FFFFFF);
                drawNoteContents(graphics, annotation, textLeft, textY, calloutLayout.scale);
            }
            y += layout.boxHeight + CALLOUT_GAP;
        }
    }

    private static CalloutLayout calloutLayout(Minecraft minecraft, List<AnnotationBox> boxes, int targetHeight) {
        if (boxes.isEmpty()) {
            return CalloutLayout.EMPTY;
        }
        float scale = chooseCalloutScale(minecraft, boxes, targetHeight);
        int noteWidth = noteWidth(scale);
        int contentWidth = contentWidth(scale);
        int inventoryColumns = inventoryColumns(contentWidth);
        int boxWidth = contentWidth + CALLOUT_BOX_X_PADDING;
        List<AnnotationLayout> annotations = new ArrayList<>();
        for (AnnotationBox box : boxes) {
            AnnotationLayout annotationLayout = annotationLayout(minecraft, box, scale, inventoryColumns);
            annotations.add(annotationLayout);
        }
        PackedColumns columns = packColumns(annotations);
        int columnWidth = boxWidth + CALLOUT_BOX_X_OFFSET + CALLOUT_BOX_OUTER_MARGIN;
        int leftWidth = columns.left.layouts.isEmpty() ? 40 : columnWidth;
        int rightWidth = columns.right.layouts.isEmpty() ? 40 : columnWidth;
        return new CalloutLayout(scale, noteWidth, contentWidth, inventoryColumns, boxWidth, columns.left, columns.right, leftWidth, rightWidth, Math.max(columns.left.height, columns.right.height));
    }

    private static float chooseCalloutScale(Minecraft minecraft, List<AnnotationBox> boxes, int targetHeight) {
        if (calloutsHeight(minecraft, boxes, CALLOUT_MAX_SCALE) <= targetHeight) {
            return CALLOUT_MAX_SCALE;
        }
        if (calloutsHeight(minecraft, boxes, CALLOUT_MIN_SCALE) > targetHeight) {
            return CALLOUT_MIN_SCALE;
        }
        float low = CALLOUT_MIN_SCALE;
        float high = CALLOUT_MAX_SCALE;
        for (int i = 0; i < 12; i++) {
            float mid = (low + high) * 0.5F;
            if (calloutsHeight(minecraft, boxes, mid) <= targetHeight) {
                low = mid;
            } else {
                high = mid;
            }
        }
        return low;
    }

    private static int calloutsHeight(Minecraft minecraft, List<AnnotationBox> boxes, float scale) {
        int inventoryColumns = inventoryColumns(contentWidth(scale));
        List<AnnotationLayout> annotations = new ArrayList<>();
        for (AnnotationBox box : boxes) {
            annotations.add(annotationLayout(minecraft, box, scale, inventoryColumns));
        }
        PackedColumns columns = packColumns(annotations);
        return Math.max(columns.left.height, columns.right.height);
    }

    private static AnnotationLayout annotationLayout(Minecraft minecraft, AnnotationBox box, float scale, int inventoryColumns) {
        BlockAnnotation annotation = box.owner.annotations.get(box.posKey);
        NoteLayout noteLayout = noteLayout(minecraft, annotation, scale);
        int inventoryRows = box.inventory.isEmpty() ? 0 : ((Math.min(box.inventory.size(), NSMConfig.PNG_CONTENT_ITEMS.get()) + inventoryColumns - 1) / inventoryColumns) * 22;
        int boxHeight = Math.max(82, 34 + noteLayout.areaHeight + inventoryRows + (box.inventory.isEmpty() ? 0 : 8));
        return new AnnotationLayout(box, noteLayout, inventoryRows, boxHeight);
    }

    private static NoteLayout noteLayout(Minecraft minecraft, BlockAnnotation annotation, float scale) {
        if (annotation == null) {
            return NoteLayout.EMPTY;
        }
        int textLogicalHeight = annotation.richText.isBlank() ? 0 : richTextLogicalHeight(minecraft, annotation.richText);
        int graffitiLogicalHeight = graffitiLogicalHeight(annotation.graffiti);
        int logicalHeight = Math.max(textLogicalHeight, graffitiLogicalHeight);
        return new NoteLayout(logicalHeight == 0 ? 0 : (int) Math.ceil(logicalHeight * scale));
    }

    private static PackedColumns packColumns(List<AnnotationLayout> annotations) {
        List<AnnotationLayout> left = new ArrayList<>();
        List<AnnotationLayout> right = new ArrayList<>();
        int leftHeight = 0;
        int rightHeight = 0;
        for (AnnotationLayout annotation : annotations) {
            if (annotations.size() > 1 && leftHeight <= rightHeight) {
                left.add(annotation);
                leftHeight = addColumnHeight(leftHeight, annotation);
            } else {
                right.add(annotation);
                rightHeight = addColumnHeight(rightHeight, annotation);
            }
        }
        return new PackedColumns(new CalloutColumn(left, leftHeight), new CalloutColumn(right, rightHeight));
    }

    private static int addColumnHeight(int currentHeight, AnnotationLayout annotation) {
        return currentHeight == 0 ? annotation.boxHeight : currentHeight + CALLOUT_GAP + annotation.boxHeight;
    }

    private static int graffitiLogicalHeight(List<GraffitiStroke> strokes) {
        float height = 0.0F;
        for (GraffitiStroke stroke : strokes) {
            if (stroke.points.size() < 2) {
                continue;
            }
            int size = graffitiPixelSize(stroke.size);
            int half = size / 2;
            for (GraffitiStroke.Point point : stroke.points) {
                height = Math.max(height, point.y() * NOTE_CANVAS_SOURCE_HEIGHT + half + 1 + NOTE_CANVAS_BOTTOM_PADDING * NOTE_CANVAS_RESOLUTION);
            }
        }
        return height <= 0.0F ? 0 : (int) Math.ceil(height / NOTE_CANVAS_RESOLUTION);
    }

    private static int richTextLogicalHeight(Minecraft minecraft, RichTextDocument document) {
        int x = NOTE_CANVAS_PADDING;
        int y = NOTE_CANVAS_PADDING;
        int lineHeight = minecraft.font.lineHeight + 3;
        int maxX = NOTE_CANVAS_LOGICAL_WIDTH - NOTE_CANVAS_PADDING;
        int bottom = 0;
        for (var glyph : document.glyphs()) {
            if (glyph.value() == '\n') {
                x = NOTE_CANVAS_PADDING;
                y += lineHeight;
                continue;
            }
            int glyphWidth = Math.max(1, minecraft.font.width(String.valueOf(glyph.value())));
            if (x + glyphWidth > maxX) {
                x = NOTE_CANVAS_PADDING;
                y += lineHeight;
            }
            bottom = Math.max(bottom, y + minecraft.font.lineHeight + 4);
            x += glyphWidth;
        }
        return bottom;
    }

    private static void drawNoteContents(GuiGraphics graphics, BlockAnnotation annotation, int x, int y, float scale) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        drawRichText(graphics, annotation.richText);
        graphics.pose().popPose();
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        float sourceScale = scale / NOTE_CANVAS_RESOLUTION;
        graphics.pose().scale(sourceScale, sourceScale, 1.0F);
        drawGraffiti(graphics, annotation.graffiti);
        graphics.pose().popPose();
    }

    private static void drawRichText(GuiGraphics graphics, RichTextDocument document) {
        Minecraft minecraft = Minecraft.getInstance();
        int x = NOTE_CANVAS_PADDING;
        int y = NOTE_CANVAS_PADDING;
        int lineHeight = minecraft.font.lineHeight + 3;
        int maxX = NOTE_CANVAS_LOGICAL_WIDTH - NOTE_CANVAS_PADDING;
        for (var glyph : document.glyphs()) {
            if (glyph.value() == '\n') {
                x = NOTE_CANVAS_PADDING;
                y += lineHeight;
                continue;
            }
            int glyphWidth = Math.max(1, minecraft.font.width(String.valueOf(glyph.value())));
            if (x + glyphWidth > maxX) {
                x = NOTE_CANVAS_PADDING;
                y += lineHeight;
            }
            graphics.drawString(minecraft.font, glyph.component(), x, y, glyph.argb(), false);
            x += glyphWidth;
        }
    }

    private static int noteWidth(float scale) {
        return Math.max(1, Math.round(NOTE_CANVAS_LOGICAL_WIDTH * scale));
    }

    private static int contentWidth(float scale) {
        return Math.max(180, noteWidth(scale));
    }

    private static int inventoryColumns(int contentWidth) {
        return Math.max(1, Math.min(CALLOUT_MAX_INVENTORY_COLUMNS, contentWidth / CALLOUT_INVENTORY_SLOT_STEP));
    }

    private static void drawGraffiti(GuiGraphics graphics, List<GraffitiStroke> strokes) {
        if (strokes.isEmpty()) {
            return;
        }
        for (GraffitiStroke stroke : strokes) {
            if (stroke.points.size() < 2) {
                continue;
            }
            int size = graffitiPixelSize(stroke.size);
            for (int i = 1; i < stroke.points.size(); i++) {
                GraffitiStroke.Point previous = stroke.points.get(i - 1);
                GraffitiStroke.Point point = stroke.points.get(i);
                int ax = Math.round(previous.x() * NOTE_CANVAS_SOURCE_WIDTH);
                int ay = Math.round(previous.y() * NOTE_CANVAS_SOURCE_HEIGHT);
                int px = Math.round(point.x() * NOTE_CANVAS_SOURCE_WIDTH);
                int py = Math.round(point.y() * NOTE_CANVAS_SOURCE_HEIGHT);
                drawThickLine(graphics, ax, ay, px, py, size, stroke.color);
            }
        }
    }

    private static int graffitiPixelSize(float size) {
        return Math.max(1, Math.round(size * NOTE_CANVAS_RESOLUTION));
    }

    private static void drawDot(GuiGraphics graphics, int x, int y, int size, int color) {
        int half = size / 2;
        guiFill(graphics, x - half, y - half, x + half + 1, y + half + 1, color);
    }

    private static void drawThickLine(GuiGraphics graphics, int ax, int ay, int bx, int by, int size, int color) {
        int steps = Math.max(Math.abs(bx - ax), Math.abs(by - ay));
        if (steps == 0) {
            drawDot(graphics, ax, ay, size, color);
            return;
        }
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            int x = Math.round(ax + (bx - ax) * t);
            int y = Math.round(ay + (by - ay) * t);
            drawDot(graphics, x, y, size, color);
        }
    }

    private static void drawInventoryIcons(GuiGraphics graphics, List<InventoryEntry> inventory, int x, int y, int limit, int columns, boolean layerMode) {
        Minecraft minecraft = Minecraft.getInstance();
        int drawn = 0;
        int countColor = layerMode ? textColor(layerMode) : 0xFF2F2213;
        for (InventoryEntry entry : inventory) {
            if (drawn >= limit) {
                graphics.drawString(minecraft.font, "…", x + (drawn % columns) * CALLOUT_INVENTORY_SLOT_STEP, y + (drawn / columns) * 22 + 5, countColor, false);
                return;
            }
            ItemStack stack = entry.toStack();
            if (!stack.isEmpty()) {
                int iconX = x + (drawn % columns) * CALLOUT_INVENTORY_SLOT_STEP;
                int iconY = y + (drawn / columns) * 22;
                renderPngItem(graphics, stack, iconX, iconY);
                graphics.drawString(minecraft.font, "x" + entry.count(), iconX + 17, iconY + 6, countColor, false);
                drawn++;
            }
        }
    }

    private static int panelFill(boolean layerMode) {
        return layerMode ? 0xEEE7F4FF : 0xEEF6E8C4;
    }

    private static int calloutFill(boolean layerMode) {
        return layerMode ? 0xEEF4FAFF : 0xEEF8EDCF;
    }

    private static int outlineColor(boolean layerMode) {
        return layerMode ? 0xFF3D6F99 : 0xFF7B5A2E;
    }

    private static int textColor(boolean layerMode) {
        return layerMode ? 0xFF173A56 : 0xFF4C3218;
    }

    private static int connectorColor(boolean layerMode) {
        return layerMode ? 0xFF3D6F99 : 0xFF6B4A24;
    }

    private static int separatorColor(boolean layerMode) {
        return layerMode ? 0xFF6EA4C8 : 0xFF9B7540;
    }

    private static int watermarkColor(boolean layerMode) {
        return layerMode ? 0x99426D8D : 0x99614A2A;
    }

    private static void renderPngItem(GuiGraphics graphics, ItemStack stack, int x, int y) {
        Minecraft minecraft = Minecraft.getInstance();
        var itemRenderer = minecraft.getItemRenderer();
        var model = itemRenderer.getModel(stack, minecraft.level, minecraft.player, 0);
        boolean flatLighting = !model.usesBlockLight();
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(x + 8.0F, y + 8.0F, 150.0F);
            graphics.pose().mulPoseMatrix(new Matrix4f().scaling(1.0F, -1.0F, 1.0F));
            graphics.pose().scale(16.0F, 16.0F, 16.0F);
            if (flatLighting) {
                Lighting.setupForFlatItems();
            }
            itemRenderer.render(stack, ItemDisplayContext.GUI, false, graphics.pose(), new PngItemBufferSource(graphics.bufferSource()), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, model);
            graphics.flush();
            ClientSceneRenderer.bindActiveRenderTarget();
        } finally {
            if (flatLighting) {
                Lighting.setupFor3DItems();
            }
            graphics.pose().popPose();
        }
    }

    private record PngItemBufferSource(MultiBufferSource delegate) implements MultiBufferSource {
        @Override
        public VertexConsumer getBuffer(RenderType renderType) {
            return delegate.getBuffer(ClientSceneRenderer.pngItemRenderType(renderType));
        }
    }

    private static void drawLine(GuiGraphics graphics, int ax, int ay, int bx, int by, int color) {
        int steps = Math.max(Math.abs(bx - ax), Math.abs(by - ay));
        if (steps == 0) {
            guiFill(graphics, ax, ay, ax + 1, ay + 1, color);
            return;
        }
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            int x = Math.round(ax + (bx - ax) * t);
            int y = Math.round(ay + (by - ay) * t);
            guiFill(graphics, x, y, x + 2, y + 2, color);
        }
    }

    private static boolean hasNote(MainSelection owner, String posKey) {
        BlockAnnotation annotation = owner.annotations.get(posKey);
        return annotation != null && annotation.hasVisibleContent();
    }

    private static Set<Integer> notedLayers(List<ClientSceneRenderer.SceneBlock> blocks) {
        Set<Integer> result = new HashSet<>();
        for (ClientSceneRenderer.SceneBlock block : blocks) {
            if (hasNote(block.owner(), block.block().pos)) {
                result.add(block.block().blockPos().getY());
            }
        }
        return result;
    }

    private static List<AnnotationBox> annotationBoxes(List<ClientSceneRenderer.SceneBlock> blocks, boolean showBlockContents) {
        List<AnnotationBox> result = new ArrayList<>();
        for (ClientSceneRenderer.SceneBlock block : blocks) {
            BlockAnnotation annotation = block.owner().annotations.get(block.block().pos);
            boolean hasAnnotation = annotation != null && annotation.hasVisibleContent();
            boolean hasContents = showBlockContents && !block.block().inventory.isEmpty();
            if (hasAnnotation || hasContents) {
                result.add(new AnnotationBox(block.block().pos, block.owner(), showBlockContents ? block.block().inventory : List.of()));
            }
        }
        return result;
    }

    private static List<ClientSceneRenderer.BoundsOverlay> boundsOverlays(MainSelection selection) {
        List<ClientSceneRenderer.BoundsOverlay> overlays = new ArrayList<>();
        for (SubSelection subSelection : selection.subSelections) {
            overlays.add(new ClientSceneRenderer.BoundsOverlay(subSelection.bounds, subSelection.colorArgb));
        }
        return overlays;
    }

    private record AnnotationBox(String posKey, MainSelection owner, List<InventoryEntry> inventory) {
    }

    private record CalloutLayout(float scale, int noteWidth, int contentWidth, int inventoryColumns, int boxWidth, CalloutColumn left, CalloutColumn right, int leftWidth, int rightWidth, int totalHeight) {
        private static final CalloutLayout EMPTY = new CalloutLayout(CALLOUT_MAX_SCALE, ClientPngExporter.noteWidth(CALLOUT_MAX_SCALE), ClientPngExporter.contentWidth(CALLOUT_MAX_SCALE), ClientPngExporter.inventoryColumns(ClientPngExporter.contentWidth(CALLOUT_MAX_SCALE)), ClientPngExporter.contentWidth(CALLOUT_MAX_SCALE) + CALLOUT_BOX_X_PADDING, CalloutColumn.EMPTY, CalloutColumn.EMPTY, 40, 40, 0);
    }

    private record PackedColumns(CalloutColumn left, CalloutColumn right) {
    }

    private record CalloutColumn(List<AnnotationLayout> layouts, int height) {
        private static final CalloutColumn EMPTY = new CalloutColumn(List.of(), 0);
    }

    private record AnnotationLayout(AnnotationBox box, NoteLayout note, int inventoryRows, int boxHeight) {
    }

    private record NoteLayout(int areaHeight) {
        private static final NoteLayout EMPTY = new NoteLayout(0);
    }

    private enum Side {
        LEFT,
        RIGHT
    }
}
