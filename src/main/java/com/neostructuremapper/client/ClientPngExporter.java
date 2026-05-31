package com.neostructuremapper.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.neostructuremapper.NSMConfig;
import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.data.BlockAnnotation;
import com.neostructuremapper.data.GraffitiStroke;
import com.neostructuremapper.data.InventoryEntry;
import com.neostructuremapper.data.MainSelection;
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
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

public final class ClientPngExporter {
    private static final float FIXED_ISOMETRIC_YAW = 45.0F;
    private static final float FIXED_ISOMETRIC_PITCH = 35.264F;
    private static final float PNG_TEXT_SCALE = 2.0F;
    private static final int INFO_WIDTH = 760;
    private static final int INFO_MARGIN = 18;
    private static final int TEXT_LINE_STEP = 24;
    private static final int CALLOUT_BOX_WIDTH = 570;
    private static final int CALLOUT_TEXT_WIDTH = 510;
    private static final int CALLOUT_BOX_X_OFFSET = 18;
    private static final int CALLOUT_TEXT_X_OFFSET = 36;
    private static final int NOTE_CANVAS_SOURCE_WIDTH = 255;
    private static final int NOTE_CANVAS_SOURCE_HEIGHT = 284;

    private ClientPngExporter() {
    }

    public static Path export(MainSelection selection, SelectionDatabase context, boolean portable, float yaw, float pitch, int peeledLayers, boolean layerMode) throws IOException {
        Minecraft minecraft = Minecraft.getInstance();
        List<ClientSceneRenderer.SceneBlock> blocks = ClientSceneRenderer.collect(selection, context, portable);
        SelectionBounds bounds = ClientSceneRenderer.bounds(blocks, selection.bounds);
        List<AnnotationBox> annotationBoxes = annotationBoxes(blocks, NSMConfig.PNG_SHOW_BLOCK_CONTENTS.get());
        float exportYaw = NSMConfig.PNG_VIEW_MODE.get() == NSMConfig.PngViewMode.FIXED ? FIXED_ISOMETRIC_YAW : yaw;
        float exportPitch = NSMConfig.PNG_VIEW_MODE.get() == NSMConfig.PngViewMode.FIXED ? FIXED_ISOMETRIC_PITCH : pitch;
        int modelWidth = Math.max(INFO_WIDTH + 80, (bounds.sizeX() + bounds.sizeZ()) * 42 + 260);
        int modelAreaHeight = Math.max(396, bounds.sizeY() * 58 + (bounds.sizeX() + bounds.sizeZ()) * 22 + 96);
        int calloutWidth = annotationBoxes.isEmpty() ? 80 : CALLOUT_BOX_X_OFFSET + CALLOUT_BOX_WIDTH + 48;
        int infoHeight = exportInfoHeight(selection);
        int modelY = infoHeight + 48;
        int width = modelWidth + calloutWidth;
        int height = Math.max(modelY + modelAreaHeight + 44, 130 + estimateCalloutsHeight(minecraft, annotationBoxes) + 34);

        Path directory = SelectionStorage.exportDirectory();
        Files.createDirectories(directory);
        Path path = EssExporter.uniquePath(directory, EssExporter.baseName(selection), ".png");

        RenderTarget mainTarget = minecraft.getMainRenderTarget();
        TextureTarget target = new TextureTarget(width, height, true, Minecraft.ON_OSX);
        boolean projectionBackedUp = false;
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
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
            float farPlane = ClientHooks.getGuiFarPlane();
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0F, width, height, 0.0F, 1000.0F, farPlane), VertexSorting.ORTHOGRAPHIC_Z);
            modelView.pushMatrix();
            modelViewPushed = true;
            modelView.translation(0.0F, 0.0F, 10000.0F - farPlane);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.viewport(0, 0, width, height);
            GuiGraphics graphics = new GuiGraphics(minecraft, minecraft.renderBuffers().bufferSource());
            drawBlueprintBackground(graphics, width, height, layerMode);
            int modelX = 40;
            int modelW = modelWidth - 80;
            int modelH = modelAreaHeight;
            drawExportInfo(graphics, selection, modelX, 24, layerMode);
            drawModel(graphics, selection, blocks, bounds, modelX, modelY, modelW, modelH, exportYaw, exportPitch, peeledLayers, layerMode);
            drawCallouts(graphics, selection, blocks, bounds, annotationBoxes, modelX, modelY, modelW, modelH, modelWidth + 24, exportYaw, exportPitch, layerMode);
            drawScaledString(graphics, NeoStructureMapper.MOD_NAME, width - scaledStringWidth(minecraft, NeoStructureMapper.MOD_NAME) - 34, height - 44, 0x99614A2A);
            graphics.flush();
            try (NativeImage image = Screenshot.takeScreenshot(target)) {
                image.writeToFile(path);
            }
        } finally {
            if (modelViewPushed) {
                modelView.popMatrix();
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
        guiFill(graphics, x, y, x + INFO_WIDTH, y + height, 0xEEF6E8C4);
        guiOutline(graphics, x, y, INFO_WIDTH, height, 0xFF7B5A2E);
        drawScaledString(graphics, tr("gui.neostructuremapper.title_with_id", selection.displayComponent(), selection.id), x + INFO_MARGIN, y + 18, 0xFF4C3218);
        int lineY = y + 18 + TEXT_LINE_STEP;
        for (SubSelection subSelection : selection.subSelections) {
            drawScaledString(graphics, tr("gui.neostructuremapper.title_with_id", subSelection.displayComponent(), subSelection.id), x + INFO_MARGIN, lineY, subSelection.colorArgb);
            lineY += TEXT_LINE_STEP;
        }
        drawScaledString(graphics, tr("png.neostructuremapper.export_mode", exportModeName(layerMode)), x + INFO_MARGIN, lineY, 0xFF4C3218);
        lineY += TEXT_LINE_STEP;
        drawScaledString(graphics, tr("png.neostructuremapper.export_time", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))), x + INFO_MARGIN, lineY, 0xFF4C3218);
        lineY += TEXT_LINE_STEP;
        if (minecraft.player != null) {
            String label = tr("png.neostructuremapper.exporter_label");
            int avatarSize = scaledLineHeight(minecraft);
            int labelX = x + INFO_MARGIN;
            int avatarX = labelX + scaledStringWidth(minecraft, label) + 6;
            int nameX = avatarX + avatarSize + 6;
            drawScaledString(graphics, label, labelX, lineY, 0xFF4C3218);
            PlayerFaceRenderer.draw(graphics, minecraft.player.getSkin().texture(), avatarX, lineY, avatarSize);
            drawScaledString(graphics, minecraft.player.getGameProfile().getName(), nameX, lineY, 0xFF4C3218);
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

    private static void drawScaledWordWrap(GuiGraphics graphics, Component text, int x, int y, int width, int color) {
        Minecraft minecraft = Minecraft.getInstance();
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().scale(PNG_TEXT_SCALE, PNG_TEXT_SCALE, 1.0F);
        graphics.drawWordWrap(minecraft.font, text, 0, 0, unscaledWidth(width), color);
        graphics.pose().popPose();
    }

    private static int scaledStringWidth(Minecraft minecraft, String text) {
        return Math.round(minecraft.font.width(text) * PNG_TEXT_SCALE);
    }

    private static int scaledLineHeight(Minecraft minecraft) {
        return Math.round(minecraft.font.lineHeight * PNG_TEXT_SCALE);
    }

    private static int scaledWordWrapHeight(Minecraft minecraft, Component text, int width) {
        return Math.round(minecraft.font.wordWrapHeight(text, unscaledWidth(width)) * PNG_TEXT_SCALE);
    }

    private static int unscaledWidth(int scaledWidth) {
        return Math.max(1, Math.round(scaledWidth / PNG_TEXT_SCALE));
    }

    private static void drawCallouts(GuiGraphics graphics, MainSelection selection, List<ClientSceneRenderer.SceneBlock> blocks, SelectionBounds bounds, List<AnnotationBox> boxes, int modelX, int modelY, int modelW, int modelH, int boxX, float yaw, float pitch, boolean layerMode) {
        Minecraft minecraft = Minecraft.getInstance();
        Map<String, ClientSceneRenderer.ProjectedBlock> projected = new HashMap<>();
        List<ClientSceneRenderer.ProjectedBlock> projectedBlocks = layerMode
                ? ClientSceneRenderer.projectLayered(blocks, bounds, modelX + 6, modelY + 6, modelW - 12, modelH - 12, 1.0F, yaw, pitch, 0.0F, 0.0F, null)
                : ClientSceneRenderer.project(blocks, bounds, modelX + 6, modelY + 6, modelW - 12, modelH - 12, 1.0F, yaw, pitch);
        for (ClientSceneRenderer.ProjectedBlock block : projectedBlocks) {
            projected.put(block.sceneBlock().block().pos, block);
        }
        int y = 130;
        for (AnnotationBox box : boxes) {
            BlockAnnotation annotation = box.owner.annotations.get(box.posKey);
            NoteLayout noteLayout = noteLayout(minecraft, annotation);
            int inventoryRows = box.inventory.isEmpty() ? 0 : ((Math.min(box.inventory.size(), NSMConfig.PNG_CONTENT_ITEMS.get()) + 7) / 8) * 22;
            int boxHeight = Math.max(82, 34 + noteLayout.areaHeight + inventoryRows + (box.inventory.isEmpty() ? 0 : 8));
            int boxLeft = boxX + CALLOUT_BOX_X_OFFSET;
            int textLeft = boxX + CALLOUT_TEXT_X_OFFSET;
            ClientSceneRenderer.ProjectedBlock point = projected.get(box.posKey);
            if (point != null) {
                drawLine(graphics, point.x(), point.y(), boxX, y + 18, 0xFF6B4A24);
                guiHLine(graphics, boxX, boxLeft, y + 18, 0xFF6B4A24);
            }
            guiFill(graphics, boxLeft, y, boxLeft + CALLOUT_BOX_WIDTH, y + boxHeight, 0xEEF8EDCF);
            guiOutline(graphics, boxLeft, y, CALLOUT_BOX_WIDTH, boxHeight, 0xFF7B5A2E);
            int textY = y + 12;
            if (!box.inventory.isEmpty()) {
                drawInventoryIcons(graphics, box.inventory, textLeft, textY, NSMConfig.PNG_CONTENT_ITEMS.get());
                textY += inventoryRows + 2;
                guiHLine(graphics, textLeft, textLeft + CALLOUT_TEXT_WIDTH, textY, 0xFF9B7540);
                textY += 8;
            }
            if (annotation != null && noteLayout.areaHeight > 0) {
                guiFill(graphics, textLeft, textY, textLeft + CALLOUT_TEXT_WIDTH, textY + noteLayout.areaHeight, 0x22FFFFFF);
                if (!annotation.richText.isBlank()) {
                    drawScaledWordWrap(graphics, annotation.richText.asComponent(Integer.MAX_VALUE, false), textLeft, textY, CALLOUT_TEXT_WIDTH, 0xFF2F2213);
                }
                drawGraffiti(graphics, annotation.graffiti, textLeft, textY, CALLOUT_TEXT_WIDTH, noteLayout.graffitiHeight);
            }
            y += boxHeight + 18;
        }
    }

    private static int estimateCalloutsHeight(Minecraft minecraft, List<AnnotationBox> boxes) {
        int height = 0;
        for (AnnotationBox box : boxes) {
            height += annotationBoxHeight(minecraft, box) + 18;
        }
        return Math.max(0, height - 18);
    }

    private static int annotationBoxHeight(Minecraft minecraft, AnnotationBox box) {
        BlockAnnotation annotation = box.owner.annotations.get(box.posKey);
        NoteLayout noteLayout = noteLayout(minecraft, annotation);
        int inventoryRows = box.inventory.isEmpty() ? 0 : ((Math.min(box.inventory.size(), NSMConfig.PNG_CONTENT_ITEMS.get()) + 7) / 8) * 22;
        return Math.max(82, 34 + noteLayout.areaHeight + inventoryRows + (box.inventory.isEmpty() ? 0 : 8));
    }

    private static NoteLayout noteLayout(Minecraft minecraft, BlockAnnotation annotation) {
        if (annotation == null) {
            return NoteLayout.EMPTY;
        }
        int textHeight = annotation.richText.isBlank() ? 0 : scaledWordWrapHeight(minecraft, annotation.richText.asComponent(Integer.MAX_VALUE, false), CALLOUT_TEXT_WIDTH);
        int graffitiHeight = annotation.graffiti.isEmpty() ? 0 : proportionalCanvasHeight(CALLOUT_TEXT_WIDTH);
        return new NoteLayout(Math.max(textHeight, graffitiHeight), graffitiHeight);
    }

    private static int proportionalCanvasHeight(int width) {
        return Math.round(width * NOTE_CANVAS_SOURCE_HEIGHT / (float) NOTE_CANVAS_SOURCE_WIDTH);
    }

    private static void drawGraffiti(GuiGraphics graphics, List<GraffitiStroke> strokes, int x, int y, int w, int h) {
        if (strokes.isEmpty() || h <= 0) {
            return;
        }
        float canvasScale = w / (float) NOTE_CANVAS_SOURCE_WIDTH;
        for (GraffitiStroke stroke : strokes) {
            GraffitiStroke.Point previous = null;
            int size = Math.max(1, Math.round(stroke.size * canvasScale));
            for (GraffitiStroke.Point point : stroke.points) {
                int px = x + Math.round(point.x() * NOTE_CANVAS_SOURCE_WIDTH * canvasScale);
                int py = y + Math.round(point.y() * NOTE_CANVAS_SOURCE_HEIGHT * canvasScale);
                if (previous == null) {
                    drawDot(graphics, px, py, size, stroke.color);
                } else {
                    int ax = x + Math.round(previous.x() * NOTE_CANVAS_SOURCE_WIDTH * canvasScale);
                    int ay = y + Math.round(previous.y() * NOTE_CANVAS_SOURCE_HEIGHT * canvasScale);
                    drawThickLine(graphics, ax, ay, px, py, size, stroke.color);
                }
                previous = point;
            }
        }
    }

    private static void drawDot(GuiGraphics graphics, int x, int y, int size, int color) {
        int radius = Math.max(1, size / 2);
        guiFill(graphics, x - radius, y - radius, x + radius + 1, y + radius + 1, color);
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

    private static void drawInventoryIcons(GuiGraphics graphics, List<InventoryEntry> inventory, int x, int y, int limit) {
        Minecraft minecraft = Minecraft.getInstance();
        int drawn = 0;
        for (InventoryEntry entry : inventory) {
            if (drawn >= limit) {
                graphics.drawString(minecraft.font, "…", x + drawn * 38, y + 5, 0xFF2F2213, false);
                return;
            }
            ItemStack stack = entry.toStack();
            if (!stack.isEmpty()) {
                int iconX = x + (drawn % 8) * 38;
                int iconY = y + (drawn / 8) * 22;
                graphics.renderItem(stack, iconX, iconY);
                graphics.drawString(minecraft.font, "x" + entry.count(), iconX + 17, iconY + 6, 0xFF2F2213, false);
                drawn++;
            }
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

    private record NoteLayout(int areaHeight, int graffitiHeight) {
        private static final NoteLayout EMPTY = new NoteLayout(0, 0);
    }
}
