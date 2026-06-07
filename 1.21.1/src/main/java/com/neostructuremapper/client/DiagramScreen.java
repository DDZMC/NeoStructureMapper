package com.neostructuremapper.client;

import com.google.gson.JsonObject;
import com.neostructuremapper.NSMConfig;
import com.neostructuremapper.data.BlockAnnotation;
import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.data.GraffitiStroke;
import com.neostructuremapper.data.InventoryEntry;
import com.neostructuremapper.data.MainSelection;
import com.neostructuremapper.data.PositionKey;
import com.neostructuremapper.data.RichTextDocument;
import com.neostructuremapper.data.SavedBlock;
import com.neostructuremapper.data.SelectionAlgorithms;
import com.neostructuremapper.data.SelectionBounds;
import com.neostructuremapper.data.SelectionDatabase;
import com.neostructuremapper.data.SelectionStorage;
import com.neostructuremapper.data.SubSelection;
import com.neostructuremapper.network.payload.DiagramActionPayload;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class DiagramScreen extends Screen {
    private static final float GUI_SCALE = 0.6F;
    private static final int NOTE_CANVAS_RESOLUTION = 2;
    private static final int NOTE_CANVAS_LOGICAL_WIDTH = 255;
    private static final int NOTE_CANVAS_LOGICAL_HEIGHT = 284;
    private static final int NOTE_CANVAS_SOURCE_WIDTH = NOTE_CANVAS_LOGICAL_WIDTH * NOTE_CANVAS_RESOLUTION;
    private static final int NOTE_CANVAS_SOURCE_HEIGHT = NOTE_CANVAS_LOGICAL_HEIGHT * NOTE_CANVAS_RESOLUTION;
    private static final int NOTE_CANVAS_PADDING = 8;
    private static final float BRUSH_MIN_SIZE = 0.5F;
    private static final float BRUSH_MAX_SIZE = 18.0F;
    private final boolean portable;
    private final int sourceId;
    private final int selectedSlot;
    private SelectionDatabase contextDatabase;
    private MainSelection selection;
    private int peeledLayers;
    private boolean layerMode;
    private Integer layerFocusY;
    private float mainZoom = 1.0F;
    private float mainYaw = 35.0F;
    private float mainPitch = 24.0F;
    private float mainPanX;
    private float mainPanY;
    private boolean rotatingMainModel;
    private boolean panningMainModel;
    private float subZoom = 0.9F;
    private float subYaw = 35.0F;
    private float subPitch = 24.0F;
    private boolean rotatingSubModel;
    private double lastMouseX;
    private double lastMouseY;
    private String hoveredBlock;
    private String activeBlock;
    private Mode mode = Mode.NOTE;
    private int selectedColorIndex = 15;
    private boolean currentBold;
    private boolean currentItalic;
    private int noteCursor;
    private BlockPos subStart;
    private Integer subStartOwnerId;
    private Tool drawTool = Tool.TEXT;
    private float brushSize = 4.0F;
    private GraffitiStroke activeStroke;
    private boolean erasingGraffiti;
    private boolean graffitiErased;
    private boolean draggingBrushSlider;
    private boolean clearGraffitiConfirm;
    private String renamingMain;
    private Integer renamingSub;
    private Integer expandedSubId;
    private int subTagScroll;
    private boolean exportMenu;
    private int pendingPngExportTicks;
    private Component notice;
    private boolean noticeError;
    private int noticeTicks;
    private int layoutWidth;
    private int layoutHeight;

    private int windowX;
    private int windowY;
    private int windowW;
    private int windowH;
    private int toolbarX;
    private int toolbarY;
    private int modelX;
    private int modelY;
    private int modelW;
    private int modelH;
    private int sideX;
    private int sideY;
    private int sideW;
    private int sideH;
    private int noteX;
    private int noteY;
    private int noteW;
    private int noteH;

    public DiagramScreen(MainSelection selection, String contextJson, boolean portable, int sourceId, int selectedSlot) {
        super(Component.translatable("screen.neostructuremapper.diagram"));
        this.selection = selection;
        this.portable = portable;
        this.sourceId = sourceId;
        this.selectedSlot = selectedSlot;
        this.contextDatabase = contextJson == null || contextJson.isBlank() ? new SelectionDatabase() : DiagramDataCodec.databaseFromJson(contextJson);
    }

    public boolean isSameSource(boolean portable, int sourceId, int selectedSlot) {
        return this.portable == portable && this.sourceId == sourceId && (!portable || this.selectedSlot == selectedSlot);
    }

    public void refreshData(MainSelection selection, String contextJson) {
        this.selection = selection;
        this.contextDatabase = contextJson == null || contextJson.isBlank() ? new SelectionDatabase() : DiagramDataCodec.databaseFromJson(contextJson);
        boolean needsLayout = false;
        if (activeBlock != null && sceneBlockFor(activeBlock) == null) {
            activeBlock = null;
            expandedSubId = null;
            renamingSub = null;
            subTagScroll = 0;
            clearGraffitiConfirm = false;
            needsLayout = true;
        }
        if (subStart != null && !currentSceneBounds().contains(subStart)) {
            clearSubStart();
        }
        if (needsLayout) {
            init();
        }
    }

    public void showNotice(Component message, boolean error) {
        notice = message;
        noticeError = error;
        noticeTicks = 180;
    }

    @Override
    protected void init() {
        layoutWidth = Math.max(1, Math.round(width / GUI_SCALE));
        layoutHeight = Math.max(1, Math.round(height / GUI_SCALE));
        windowW = Math.min(layoutWidth - 36, activeBlock == null ? 940 : 1160);
        windowH = Math.min(layoutHeight - 36, 680);
        windowW = Math.max(640, windowW);
        windowH = Math.max(420, windowH);
        windowX = (layoutWidth - windowW) / 2;
        windowY = (layoutHeight - windowH) / 2;
        toolbarX = windowX + 16;
        toolbarY = windowY + 54;
        modelX = windowX + 70;
        modelY = windowY + 54;
        if (activeBlock == null) {
            modelW = windowW - 94;
        } else {
            int availableW = windowX + windowW - modelX - 16;
            int provisionalModelH = windowH - 112;
            int heightLimitedNoteW = Math.round((provisionalModelH / 2.0F) * NOTE_CANVAS_LOGICAL_WIDTH / NOTE_CANVAS_LOGICAL_HEIGHT);
            int desiredSideW = Math.max(240, heightLimitedNoteW + 90);
            int maxSideW = Math.max(240, availableW - 342);
            desiredSideW = Math.min(desiredSideW, maxSideW);
            modelW = Math.max(330, availableW - desiredSideW - 12);
        }
        modelH = windowH - 112;
        sideX = modelX + modelW + 12;
        sideY = modelY;
        sideW = windowX + windowW - sideX - 16;
        sideH = modelH;
        noteX = sideX + 14;
        noteY = sideY + 34;
        int maxNoteW = Math.max(120, sideW - 88);
        int maxNoteH = Math.max(120, sideH / 2);
        float noteScale = Math.max(0.45F, Math.min(maxNoteW / (float) NOTE_CANVAS_LOGICAL_WIDTH, maxNoteH / (float) NOTE_CANVAS_LOGICAL_HEIGHT));
        noteW = Math.round(NOTE_CANVAS_LOGICAL_WIDTH * noteScale);
        noteH = Math.round(NOTE_CANVAS_LOGICAL_HEIGHT * noteScale);
        if (activeBlock != null) {
            int usedSideW = Math.max(240, noteW + 88);
            if (usedSideW < sideW - 8) {
                int reclaimed = sideW - usedSideW;
                modelW += reclaimed;
                sideX += reclaimed;
                sideW = usedSideW;
                noteX = sideX + 14;
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int uiMouseX = toUiMouse(mouseX);
        int uiMouseY = toUiMouse(mouseY);
        graphics.pose().pushPose();
        graphics.pose().scale(GUI_SCALE, GUI_SCALE, 1.0F);
        try {
            drawWindow(graphics);
            hoveredBlock = findHoveredBlock(uiMouseX, uiMouseY);
            drawToolbar(graphics);
            drawTopBar(graphics);
            drawModel(graphics);
            drawFooter(graphics);
            if (activeBlock != null) {
                drawSidePanel(graphics, uiMouseX, uiMouseY);
            }
            drawExportMenu(graphics);
            super.render(graphics, uiMouseX, uiMouseY, partialTick);
            drawNotice(graphics);
            if (!drawButtonTooltip(graphics, uiMouseX, uiMouseY)) {
                drawHoverTooltip(graphics, uiMouseX, uiMouseY);
            }
        } finally {
            graphics.pose().popPose();
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void renderTransparentBackground(GuiGraphics graphics) {
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        mouseX = toUiMouse(mouseX);
        mouseY = toUiMouse(mouseY);
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (handleToolbarClick(mouseX, mouseY)) {
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && inRect(mouseX, mouseY, modelX, windowY + 16, modelW, 26)) {
            renamingMain = selection.name;
            return true;
        }
        if (activeBlock != null && handleSideClick(mouseX, mouseY, button)) {
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && hasShiftDown() && mode == Mode.SELECT && subStart != null && inRect(mouseX, mouseY, modelX, modelY, modelW, modelH)) {
            clearSubStart();
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE && inRect(mouseX, mouseY, modelX, modelY, modelW, modelH)) {
            panningMainModel = true;
            return true;
        }
        if (hoveredBlock != null && inRect(mouseX, mouseY, modelX, modelY, modelW, modelH)) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                rotatingMainModel = true;
                return true;
            }
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                handleModelRightClick(hoveredBlock);
                return true;
            }
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inRect(mouseX, mouseY, modelX, modelY, modelW, modelH)) {
            rotatingMainModel = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        mouseX = toUiMouse(mouseX);
        mouseY = toUiMouse(mouseY);
        dragX /= GUI_SCALE;
        dragY /= GUI_SCALE;
        if (draggingBrushSlider) {
            updateBrushSizeFromMouse(mouseX);
            return true;
        }
        if (activeBlock != null && erasingGraffiti && inRect(mouseX, mouseY, noteX, noteY, noteW, noteH)) {
            graffitiErased |= eraseGraffitiAt(mouseX, mouseY);
            return true;
        }
        if (activeBlock != null && activeStroke != null && inRect(mouseX, mouseY, noteX, noteY, noteW, noteH)) {
            activeStroke.points.add(new GraffitiStroke.Point((float) ((mouseX - noteX) / noteW), (float) ((mouseY - noteY) / noteH)));
            return true;
        }
        if (rotatingSubModel && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            subYaw += (float) (mouseX - lastMouseX) * 0.55F;
            subPitch = Math.max(-80.0F, Math.min(80.0F, subPitch + (float) (mouseY - lastMouseY) * 0.55F));
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            return true;
        }
        if (rotatingMainModel && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            mainYaw += (float) (mouseX - lastMouseX) * 0.55F;
            mainPitch = Math.max(-80.0F, Math.min(80.0F, mainPitch + (float) (mouseY - lastMouseY) * 0.55F));
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            return true;
        }
        if (panningMainModel && button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            mainPanX += (float) (mouseX - lastMouseX);
            mainPanY += (float) (mouseY - lastMouseY);
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        mouseX = toUiMouse(mouseX);
        mouseY = toUiMouse(mouseY);
        rotatingMainModel = false;
        panningMainModel = false;
        rotatingSubModel = false;
        if (draggingBrushSlider) {
            draggingBrushSlider = false;
            return true;
        }
        if (activeStroke != null) {
            if (activeStroke.points.size() < 2) {
                activeAnnotation().graffiti.remove(activeStroke);
            } else {
                saveActiveAnnotation();
            }
            activeStroke = null;
            return true;
        }
        if (erasingGraffiti) {
            if (graffitiErased) {
                saveActiveAnnotation();
            }
            erasingGraffiti = false;
            graffitiErased = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        mouseX = toUiMouse(mouseX);
        mouseY = toUiMouse(mouseY);
        if (inRect(mouseX, mouseY, modelX, modelY, modelW, modelH)) {
            mainZoom = Math.max(0.35F, Math.min(3.0F, mainZoom + (float) scrollY * 0.08F));
            return true;
        }
        if (activeBlock != null && inExpandedSubModel(mouseX, mouseY)) {
            subZoom = Math.max(0.35F, Math.min(3.0F, subZoom + (float) scrollY * 0.08F));
            return true;
        }
        if (activeBlock != null && inRect(mouseX, mouseY, subTagsX(), subTagsY(), subTagsViewportW(), subTagsViewportH())) {
            subTagScroll = clampSubTagScroll(subTagScroll - (int) Math.round(scrollY * 18));
            return true;
        }
        if (activeBlock != null && showBrushSlider() && inRect(mouseX, mouseY, brushSliderX() - 4, brushSliderY(), brushSliderW() + 8, brushSliderH())) {
            brushSize = Math.max(BRUSH_MIN_SIZE, Math.min(BRUSH_MAX_SIZE, brushSize + (float) scrollY * 0.5F));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (renamingMain != null) {
            return handleRenameMainKey(keyCode);
        }
        if (renamingSub != null) {
            return handleRenameSubKey(keyCode);
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && activeBlock != null) {
            activeBlock = null;
            renamingSub = null;
            expandedSubId = null;
            subTagScroll = 0;
            clearGraffitiConfirm = false;
            init();
            return true;
        }
        if (activeBlock != null && drawTool == Tool.TEXT && handleTextKey(keyCode)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_MINUS) {
            if (layerMode) {
                focusLowerLayer();
                return true;
            }
            peeledLayers = Math.min(SelectionAlgorithms.maxDepth(SelectionAlgorithms.shellDepths(savedBlocks())), peeledLayers + 1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_EQUAL) {
            if (layerMode) {
                focusHigherLayer();
                return true;
            }
            peeledLayers = Math.max(0, peeledLayers - 1);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (renamingMain != null) {
            if (!Character.isISOControl(codePoint)) {
                renamingMain += codePoint;
            }
            return true;
        }
        if (renamingSub != null) {
            if (!Character.isISOControl(codePoint)) {
                SubSelection subSelection = subById(renamingSub);
                if (subSelection != null) {
                    subSelection.name += codePoint;
                }
            }
            return true;
        }
        if (activeBlock != null && drawTool == Tool.TEXT && !Character.isISOControl(codePoint)) {
            activeAnnotation().richText.insert(noteCursor, String.valueOf(codePoint), colorName(selectedColorIndex), currentBold, currentItalic);
            noteCursor++;
            activeAnnotation().syncPlainText();
            saveActiveAnnotation();
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (pendingPngExportTicks > 0) {
            pendingPngExportTicks--;
            if (pendingPngExportTicks == 0) {
                exportPngClientSide();
            }
        }
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    private static int toUiMouse(double value) {
        return Math.round((float) (value / GUI_SCALE));
    }

    private int paperFill() {
        return layerMode ? 0xF8DCEEFF : 0xF8EADDBF;
    }

    private int panelFill() {
        return layerMode ? 0xF6E7F4FF : 0xF6F4E3C6;
    }

    private int modelFill() {
        return layerMode ? 0xEAF0FAFF : 0xEAF9EED3;
    }

    private int outlineColor() {
        return layerMode ? 0xFF3D6F99 : 0xFF7B5A2E;
    }

    private int textColor() {
        return layerMode ? 0xFF173A56 : 0xFF4C3218;
    }

    private int mutedTextColor() {
        return layerMode ? 0xFF426D8D : 0xFF6B5533;
    }

    private int separatorColor() {
        return layerMode ? 0xFF6EA4C8 : 0xFF9B7540;
    }

    private int notePaperFill() {
        return layerMode ? 0xFFF7FCFF : 0xFFFFFAEF;
    }

    private int buttonFill(boolean selected) {
        if (selected) {
            return layerMode ? 0xFFA8D7FF : 0xFFFFD37A;
        }
        return layerMode ? 0xFFD2E8F8 : 0xFFE7D2A7;
    }

    private void drawWindow(GuiGraphics graphics) {
        graphics.fill(windowX, windowY, windowX + windowW, windowY + windowH, paperFill());
        graphics.renderOutline(windowX, windowY, windowW, windowH, outlineColor());
        int gridColor = layerMode ? 0x24588FB2 : 0x18A98755;
        for (int x = windowX + 12; x < windowX + windowW - 12; x += 24) {
            graphics.vLine(x, windowY + 12, windowY + windowH - 12, gridColor);
        }
        for (int y = windowY + 12; y < windowY + windowH - 12; y += 24) {
            graphics.hLine(windowX + 12, windowX + windowW - 12, y, gridColor);
        }
    }

    private void drawTopBar(GuiGraphics graphics) {
        graphics.fill(modelX, windowY + 16, modelX + modelW, windowY + 42, panelFill());
        graphics.fill(modelX, windowY + 42, modelX + modelW, windowY + 44, outlineColor());
        String title = renamingMain == null ? tr("gui.neostructuremapper.title_with_id", selection.displayComponent(), selection.id) : tr("gui.neostructuremapper.rename", renamingMain + "_");
        graphics.drawCenteredString(font, title, modelX + modelW / 2, windowY + 24, textColor());
    }

    private void drawToolbar(GuiGraphics graphics) {
        drawToolButton(graphics, layerButtonX(), layerButtonY(), Icon.LAYERS, layerMode);
        graphics.fill(toolbarX - 6, toolbarY - 8, toolbarX + 36, toolbarY + 168, panelFill());
        drawToolButton(graphics, toolbarX, toolbarY, Icon.SELECT, mode == Mode.SELECT);
        drawToolButton(graphics, toolbarX, toolbarY + 40, Icon.DELETE, mode == Mode.DELETE);
        drawToolButton(graphics, toolbarX, toolbarY + 80, Icon.EXPORT, exportMenu);
        drawToolButton(graphics, toolbarX, toolbarY + 120, Icon.RESET, false);
        if (mode == Mode.SELECT) {
            for (int i = 0; i < SelectionAlgorithms.DYE_COLORS.length; i++) {
                int x = toolbarX - 6 + (i % 2) * 22;
                int y = toolbarY + 184 + (i / 2) * 22;
                graphics.fill(x, y, x + 18, y + 18, SelectionAlgorithms.DYE_COLORS[i]);
                if (i == selectedColorIndex) {
                    graphics.renderOutline(x - 1, y - 1, 20, 20, 0xFF111111);
                }
            }
        }
    }

    private void drawToolButton(GuiGraphics graphics, int x, int y, Icon icon, boolean selected) {
        graphics.fill(x, y, x + 28, y + 28, buttonFill(selected));
        graphics.renderOutline(x, y, 28, 28, outlineColor());
        drawIcon(graphics, icon, x + 3, y + 3, 22, 22, layerMode ? 0xFF173A56 : 0xFF3C2814);
    }

    private int layerButtonX() {
        return windowX + 16;
    }

    private int layerButtonY() {
        return windowY + 16;
    }

    private void drawIcon(GuiGraphics graphics, Icon icon, int x, int y, int w, int h, int color) {
        int left = x + 2;
        int right = x + w - 3;
        int top = y + 2;
        int bottom = y + h - 3;
        switch (icon) {
            case SELECT -> {
                drawDashedRect(graphics, left, top + 4, right - 4, bottom, color);
                drawPencilIcon(graphics, right - 10, top - 1, 12, 12);
            }
            case DELETE -> {
                drawDashedRect(graphics, left, top + 4, right - 4, bottom, color);
                drawEraserIcon(graphics, right - 10, top - 1, 12, 12);
            }
            case EXPORT -> {
                int boxX = left + 2;
                int boxY = top + 10;
                int boxW = right - left - 3;
                int boxH = bottom - top - 10;
                graphics.renderOutline(boxX, boxY, boxW, boxH, color);
                graphics.hLine(boxX + 3, boxX + boxW - 4, boxY + 3, color);
                int centerX = x + w / 2;
                drawThickLine(graphics, centerX, top + 2, centerX, boxY + 5, 2, color);
                drawThickLine(graphics, centerX, top + 2, centerX - 5, top + 7, 2, color);
                drawThickLine(graphics, centerX, top + 2, centerX + 5, top + 7, 2, color);
            }
            case PEN -> drawPencilIcon(graphics, x, y, w, h);
            case ERASER -> drawEraserIcon(graphics, x, y, w, h);
            case LAYERS -> drawLayerStackIcon(graphics, x, y, w, h, color);
            case RESET -> {
                int cx = x + w / 2;
                int cy = y + h / 2;
                graphics.renderOutline(cx - 6, cy - 6, 12, 12, color);
                drawThickLine(graphics, cx + 5, cy - 8, cx + 9, cy - 4, 2, color);
                drawThickLine(graphics, cx + 5, cy - 8, cx + 1, cy - 4, 2, color);
                graphics.hLine(cx - 8, cx + 4, cy - 8, color);
                graphics.vLine(cx - 8, cy - 8, cy - 1, color);
                graphics.hLine(cx - 4, cx + 8, cy + 8, color);
                graphics.vLine(cx + 8, cy + 1, cy + 8, color);
            }
        }
    }

    private void drawLayerStackIcon(GuiGraphics graphics, int x, int y, int w, int h, int color) {
        for (int i = 0; i < 3; i++) {
            int top = y + 4 + i * 5;
            int left = x + 4;
            int right = x + w - 5;
            graphics.hLine(left + 3, right, top, color);
            graphics.hLine(left, right - 3, top + 3, color);
            graphics.vLine(left, top + 1, top + 3, color);
            graphics.vLine(right, top, top + 2, color);
        }
    }

    private void drawDashedRect(GuiGraphics graphics, int left, int top, int right, int bottom, int color) {
        for (int x = left; x <= right; x += 5) {
            graphics.hLine(x, Math.min(x + 2, right), top, color);
            graphics.hLine(x, Math.min(x + 2, right), bottom, color);
        }
        for (int y = top; y <= bottom; y += 5) {
            graphics.vLine(left, y, Math.min(y + 2, bottom), color);
            graphics.vLine(right, y, Math.min(y + 2, bottom), color);
        }
    }

    private void drawPencilIcon(GuiGraphics graphics, int x, int y, int w, int h) {
        int startX = x + 4;
        int startY = y + h - 5;
        int tipX = x + w - 4;
        int tipY = y + 3;
        drawThickLine(graphics, startX - 1, startY + 1, tipX - 4, tipY + 4, 6, 0xFF3C2814);
        drawThickLine(graphics, startX, startY, tipX - 5, tipY + 5, 4, 0xFFE9C878);
        drawThickLine(graphics, tipX - 5, tipY + 5, tipX - 1, tipY + 1, 4, 0xFFB98242);
        graphics.fill(tipX - 1, tipY - 1, tipX + 2, tipY + 2, 0xFF20130A);
        graphics.fill(startX - 2, startY, startX + 2, startY + 3, 0xFF8E2E1D);
    }

    private void drawEraserIcon(GuiGraphics graphics, int x, int y, int w, int h) {
        int startX = x + 4;
        int startY = y + h - 5;
        int endX = x + w - 4;
        int endY = y + 4;
        drawThickLine(graphics, startX, startY, endX, endY, 7, 0xFF111111);
        drawThickLine(graphics, startX, startY, startX + Math.max(3, w / 4), startY - Math.max(3, h / 4), 7, 0xFFFFFFFF);
    }

    private void drawExportMenu(GuiGraphics graphics) {
        if (!exportMenu) {
            return;
        }
        String[] labels = {tr("gui.neostructuremapper.export.portable"), tr("gui.neostructuremapper.export.ess"), tr("gui.neostructuremapper.export.png")};
        int x = toolbarX + 36;
        int y = toolbarY + 80;
        int w = 128;
        graphics.fill(x, y, x + w, y + labels.length * 22 + 6, panelFill());
        graphics.renderOutline(x, y, w, labels.length * 22 + 6, outlineColor());
        for (int i = 0; i < labels.length; i++) {
            graphics.drawString(font, labels[i], x + 8, y + 8 + i * 22, layerMode ? 0xFF173A56 : 0xFF3C2814, false);
        }
    }

    private void drawModel(GuiGraphics graphics) {
        graphics.fill(modelX, modelY, modelX + modelW, modelY + modelH, modelFill());
        graphics.renderOutline(modelX, modelY, modelW, modelH, outlineColor());
        List<ClientSceneRenderer.SceneBlock> blocks = sceneBlocks();
        SelectionBounds bounds = ClientSceneRenderer.bounds(blocks, selection.bounds);
        List<ClientSceneRenderer.BoundsOverlay> overlays = subSelectionOverlays();
        if (mode == Mode.SELECT && subStart != null && hoveredBlock != null && sameSubStartOwner(ownerFor(hoveredBlock))) {
            overlays.add(new ClientSceneRenderer.BoundsOverlay(SelectionBounds.between(subStart, PositionKey.parse(hoveredBlock)), SelectionAlgorithms.dyeColor(selectedColorIndex)));
        }
        if (activeBlock != null) {
            overlays.add(blockOverlay(activeBlock, 0xFFFFB13D));
        }
        if (hoveredBlock != null && !hoveredBlock.equals(activeBlock)) {
            overlays.add(blockOverlay(hoveredBlock, 0xFFFFFF55));
        }
        if (layerMode) {
            Integer focusY = normalizedLayerFocusY(bounds);
            final Integer renderFocusY = focusY;
            float transparentAlpha = NSMConfig.LAYER_TRANSPARENCY.get().floatValue();
            ClientSceneRenderer.renderLayered(graphics, blocks, bounds, modelX + 4, modelY + 4, modelW - 8, modelH - 8, mainZoom, mainYaw, mainPitch, null, renderFocusY, (block, layerY) -> renderFocusY == null || layerY == renderFocusY ? 1.0F : transparentAlpha, false, true, overlays, mainPanX, mainPanY, GUI_SCALE);
        } else {
            ClientSceneRenderer.render(graphics, blocks, bounds, modelX + 4, modelY + 4, modelW - 8, modelH - 8, mainZoom, mainYaw, mainPitch, peeledLayers, null, overlays, mainPanX, mainPanY, GUI_SCALE);
        }
    }

    private List<ClientSceneRenderer.BoundsOverlay> subSelectionOverlays() {
        List<ClientSceneRenderer.BoundsOverlay> overlays = new ArrayList<>();
        for (SubSelection subSelection : selection.subSelections) {
            overlays.add(new ClientSceneRenderer.BoundsOverlay(subSelection.bounds, subSelection.colorArgb));
        }
        return overlays;
    }

    private ClientSceneRenderer.BoundsOverlay blockOverlay(String blockKey, int color) {
        BlockPos pos = PositionKey.parse(blockKey);
        return new ClientSceneRenderer.BoundsOverlay(SelectionBounds.between(pos, pos), color);
    }

    private void drawFooter(GuiGraphics graphics) {
        String line1 = tr(layerMode ? "gui.neostructuremapper.footer.layered" : "gui.neostructuremapper.footer");
        String line2 = tr(layerMode ? "gui.neostructuremapper.footer.layered.more" : "gui.neostructuremapper.footer.more");
        graphics.fill(modelX, windowY + windowH - 52, modelX + modelW, windowY + windowH - 18, layerMode ? 0xDDE7F4FF : 0xDDF4E3C6);
        graphics.drawString(font, line1, modelX + 8, windowY + windowH - 47, textColor(), false);
        graphics.drawString(font, line2, modelX + 8, windowY + windowH - 34, textColor(), false);
    }

    private void drawNotice(GuiGraphics graphics) {
        if (notice == null || noticeTicks <= 0) {
            return;
        }
        int w = Math.min(modelW - 28, font.width(notice) + 28);
        int wrapW = Math.max(80, w - 20);
        int textH = font.wordWrapHeight(notice, wrapW);
        int h = Math.max(22, textH + 12);
        int x = modelX + (modelW - w) / 2;
        int y = modelY + 12;
        int fill = noticeError ? 0xF8E7B6A3 : (layerMode ? 0xF8D2E8F8 : 0xF8D9E8B2);
        int border = noticeError ? 0xFF8E2E1D : (layerMode ? outlineColor() : 0xFF4E7A2C);
        graphics.fill(x, y, x + w, y + h, fill);
        graphics.renderOutline(x, y, w, h, border);
        graphics.drawWordWrap(font, notice, x + 10, y + 7, wrapW, noticeError ? 0xFF2F2213 : textColor());
        noticeTicks--;
        if (noticeTicks <= 0) {
            notice = null;
        }
    }

    private void drawSidePanel(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.fill(sideX, sideY, sideX + sideW, sideY + sideH, panelFill());
        graphics.renderOutline(sideX, sideY, sideW, sideH, outlineColor());
        graphics.drawString(font, tr("gui.neostructuremapper.note"), sideX + 12, sideY + 12, textColor(), false);
        graphics.fill(sideX + sideW - 24, sideY + 6, sideX + sideW - 8, sideY + 22, layerMode ? buttonFill(true) : 0xFFE7B6A3);
        graphics.drawCenteredString(font, "X", sideX + sideW - 16, sideY + 10, layerMode ? textColor() : 0xFF3C1812);
        drawNoteEditor(graphics);
        drawColorAndBrushBar(graphics);
        drawSubTags(graphics);
    }

    private void drawNoteEditor(GuiGraphics graphics) {
        graphics.fill(noteX, noteY, noteX + noteW, noteY + noteH, notePaperFill());
        graphics.renderOutline(noteX, noteY, noteW, noteH, separatorColor());
        float logicalScale = noteLogicalScale();
        graphics.pose().pushPose();
        graphics.pose().translate(noteX, noteY, 0.0F);
        graphics.pose().scale(logicalScale, logicalScale, 1.0F);
        List<LaidGlyph> glyphs = layoutNote();
        for (LaidGlyph glyph : glyphs) {
            graphics.drawString(font, glyph.glyph.component(), glyph.x, glyph.y, glyph.glyph.argb(), false);
        }
        if (drawTool == Tool.TEXT) {
            CursorPos cursor = cursorPosition(noteCursor);
            graphics.fill(cursor.x, cursor.y, cursor.x + 1, cursor.y + font.lineHeight, 0xFF111111);
        }
        graphics.pose().popPose();
        float sourceScale = noteSourceScale();
        graphics.pose().pushPose();
        graphics.pose().translate(noteX, noteY, 0.0F);
        graphics.pose().scale(sourceScale, sourceScale, 1.0F);
        for (GraffitiStroke stroke : activeAnnotation().graffiti) {
            for (int i = 1; i < stroke.points.size(); i++) {
                GraffitiStroke.Point a = stroke.points.get(i - 1);
                GraffitiStroke.Point b = stroke.points.get(i);
                int ax = Math.round(a.x() * NOTE_CANVAS_SOURCE_WIDTH);
                int ay = Math.round(a.y() * NOTE_CANVAS_SOURCE_HEIGHT);
                int bx = Math.round(b.x() * NOTE_CANVAS_SOURCE_WIDTH);
                int by = Math.round(b.y() * NOTE_CANVAS_SOURCE_HEIGHT);
                drawThickLine(graphics, ax, ay, bx, by, Math.max(1, Math.round(stroke.size * NOTE_CANVAS_RESOLUTION)), stroke.color);
            }
        }
        graphics.pose().popPose();
    }

    private void drawColorAndBrushBar(GuiGraphics graphics) {
        for (int i = 0; i < SelectionAlgorithms.DYE_COLORS.length; i++) {
            int x = sideColorX(i);
            int y = sideColorY(i);
            graphics.fill(x, y, x + 12, y + 12, SelectionAlgorithms.DYE_COLORS[i]);
            if (i == selectedColorIndex) {
                graphics.renderOutline(x - 1, y - 1, 14, 14, 0xFF111111);
            }
        }
        int x = sideToolX();
        int by = sideToolY();
        drawMiniButton(graphics, x, by, 34, 16, "B", currentBold);
        drawMiniButton(graphics, x, by + 20, 34, 16, "I", currentItalic);
        drawMiniIconButton(graphics, x, by + 44, 34, 16, Icon.PEN, drawTool == Tool.PEN);
        drawMiniIconButton(graphics, x, by + 64, 34, 16, Icon.ERASER, drawTool == Tool.ERASER);
        drawClearGraffitiButton(graphics, x, clearGraffitiButtonY());
        if (showBrushSlider()) {
            graphics.drawString(font, tr("gui.neostructuremapper.brush_size", brushSizeLabel()), x - 2, by + 104, textColor(), false);
            int sx = brushSliderX();
            int sy = brushSliderY();
            int sw = brushSliderW();
            graphics.fill(sx, sy + 7, sx + sw, sy + 10, separatorColor());
            int knobX = sx + Math.round((brushSize - BRUSH_MIN_SIZE) / (BRUSH_MAX_SIZE - BRUSH_MIN_SIZE) * sw);
            graphics.fill(knobX - 3, sy + 3, knobX + 4, sy + 14, buttonFill(true));
            graphics.renderOutline(knobX - 3, sy + 3, 7, 11, outlineColor());
        }
    }

    private void drawMiniButton(GuiGraphics graphics, int x, int y, int w, int h, String label, boolean selected) {
        graphics.fill(x, y, x + w, y + h, buttonFill(selected));
        graphics.renderOutline(x, y, w, h, outlineColor());
        graphics.drawCenteredString(font, label, x + w / 2, y + 5, layerMode ? textColor() : 0xFF3C2814);
    }

    private void drawMiniIconButton(GuiGraphics graphics, int x, int y, int w, int h, Icon icon, boolean selected) {
        graphics.fill(x, y, x + w, y + h, buttonFill(selected));
        graphics.renderOutline(x, y, w, h, outlineColor());
        drawIcon(graphics, icon, x + 8, y, 18, 16, layerMode ? textColor() : 0xFF3C2814);
    }

    private void drawClearGraffitiButton(GuiGraphics graphics, int x, int y) {
        int fill = clearGraffitiConfirm ? 0xFFE85845 : buttonFill(false);
        int border = clearGraffitiConfirm ? 0xFF8E2E1D : outlineColor();
        String label = tr(clearGraffitiConfirm ? "gui.neostructuremapper.clear_graffiti_confirm" : "gui.neostructuremapper.clear_graffiti");
        graphics.fill(x, y, x + 34, y + 16, fill);
        graphics.renderOutline(x, y, 34, 16, border);
        graphics.drawCenteredString(font, label, x + 17, y + 5, clearGraffitiConfirm ? 0xFF3C2814 : (layerMode ? textColor() : 0xFF3C2814));
    }

    private int sideColorBaseX() {
        return noteX + noteW + 18;
    }

    private int sideColorX(int index) {
        return sideColorBaseX() + (index % 2) * 16;
    }

    private int sideColorY(int index) {
        return noteY + (index / 2) * 14;
    }

    private int sideToolX() {
        return sideColorBaseX() - 10;
    }

    private int sideToolY() {
        return noteY + 122;
    }

    private void drawSubTags(GuiGraphics graphics) {
        int x = subTagsX();
        int y = subTagsY();
        int viewportW = subTagsViewportW();
        int viewportH = subTagsViewportH();
        graphics.drawString(font, tr("gui.neostructuremapper.sub_tags"), x, y - 12, textColor(), false);
        MainSelection owner = ownerFor(activeBlock);
        List<SubSelection> tags = SelectionAlgorithms.subSelectionsAt(owner, activeBlock);
        if (tags.isEmpty()) {
            graphics.drawString(font, tr("gui.neostructuremapper.no_sub_tags"), x, y + 4, mutedTextColor(), false);
            return;
        }
        subTagScroll = clampSubTagScroll(subTagScroll);
        int tagY = y - subTagScroll;
        enableUiScissor(graphics, x - 2, y, x + viewportW + 2, y + viewportH);
        try {
            for (SubSelection subSelection : tags) {
                int rowH = subTagHeight(subSelection);
                if (tagY + rowH > y && tagY < y + viewportH) {
                    String label = subTagLabel(subSelection);
                    int labelW = Math.min(viewportW, 94 + font.width(label));
                    graphics.fill(x, tagY, x + labelW, tagY + 20, 0x33000000 | (subSelection.colorArgb & 0x00FFFFFF));
                    graphics.renderOutline(x, tagY, labelW, 20, 0xFF000000 | (subSelection.colorArgb & 0x00FFFFFF));
                    graphics.drawString(font, label, x + 6, tagY + 6, 0xFF2F2213, false);
                    if (isSubTagExpanded(subSelection)) {
                        drawSubModel(graphics, owner, subSelection, x + 8, tagY + 28, Math.max(40, viewportW - 16), 82);
                    }
                }
                tagY += rowH;
            }
        } finally {
            graphics.disableScissor();
        }
        drawSubTagScrollbar(graphics, tags, y, viewportH);
    }

    private int subTagsX() {
        return sideX + 14;
    }

    private int subTagsY() {
        int toolBottom = showBrushSlider() ? brushSliderY() + brushSliderH() : clearGraffitiButtonY() + 16;
        return Math.max(noteY + noteH + 18, toolBottom + 10);
    }

    private int subTagsViewportW() {
        return Math.max(40, sideW - 54);
    }

    private int subTagsViewportH() {
        return Math.max(24, sideY + sideH - subTagsY() - 8);
    }

    private int subTagHeight(SubSelection subSelection) {
        return isSubTagExpanded(subSelection) ? 118 : 24;
    }

    private boolean isSubTagExpanded(SubSelection subSelection) {
        return expandedSubId != null && expandedSubId == subSelection.id;
    }

    private int subTagContentHeight(List<SubSelection> tags) {
        int height = 0;
        for (SubSelection subSelection : tags) {
            height += subTagHeight(subSelection);
        }
        return height;
    }

    private int clampSubTagScroll(int value) {
        if (activeBlock == null) {
            return 0;
        }
        List<SubSelection> tags = SelectionAlgorithms.subSelectionsAt(ownerFor(activeBlock), activeBlock);
        int max = Math.max(0, subTagContentHeight(tags) - subTagsViewportH());
        return Math.max(0, Math.min(max, value));
    }

    private void drawSubTagScrollbar(GuiGraphics graphics, List<SubSelection> tags, int y, int viewportH) {
        int contentH = subTagContentHeight(tags);
        if (contentH <= viewportH) {
            return;
        }
        int trackX = sideX + sideW - 17;
        int trackH = viewportH;
        int maxScroll = contentH - viewportH;
        int thumbH = Math.max(18, viewportH * viewportH / contentH);
        int thumbY = y + Math.round((trackH - thumbH) * (subTagScroll / (float) maxScroll));
        graphics.fill(trackX, y, trackX + 5, y + trackH, layerMode ? 0x553D6F99 : 0x557B5A2E);
        graphics.fill(trackX, thumbY, trackX + 5, thumbY + thumbH, outlineColor());
    }

    private void enableUiScissor(GuiGraphics graphics, int minX, int minY, int maxX, int maxY) {
        graphics.enableScissor(Math.round(minX * GUI_SCALE), Math.round(minY * GUI_SCALE), Math.round(maxX * GUI_SCALE), Math.round(maxY * GUI_SCALE));
    }

    private boolean inExpandedSubModel(double mouseX, double mouseY) {
        int[] rect = expandedSubModelRect();
        return rect != null
                && inRect(mouseX, mouseY, subTagsX(), subTagsY(), subTagsViewportW(), subTagsViewportH())
                && inRect(mouseX, mouseY, rect[0], rect[1], rect[2], rect[3]);
    }

    private int[] expandedSubModelRect() {
        if (activeBlock == null || expandedSubId == null) {
            return null;
        }
        int x = subTagsX();
        int y = subTagsY();
        int viewportW = subTagsViewportW();
        int tagY = y - subTagScroll;
        for (SubSelection subSelection : SelectionAlgorithms.subSelectionsAt(ownerFor(activeBlock), activeBlock)) {
            if (isSubTagExpanded(subSelection)) {
                return new int[]{x + 8, tagY + 28, Math.max(40, viewportW - 16), 82};
            }
            tagY += subTagHeight(subSelection);
        }
        return null;
    }

    private void drawSubModel(GuiGraphics graphics, MainSelection owner, SubSelection subSelection, int x, int y, int w, int h) {
        graphics.fill(x, y, x + w, y + h, 0x66FFFFFF);
        graphics.renderOutline(x, y, w, h, outlineColor());
        List<SubSelection> connected = connectedSubSelections(owner, subSelection);
        SelectionBounds renderBounds = unionBounds(connected);
        List<ClientSceneRenderer.SceneBlock> blocks = new ArrayList<>();
        for (ClientSceneRenderer.SceneBlock block : sceneBlocks()) {
            if (containsAny(connected, block.block().pos)) {
                blocks.add(block);
            }
        }
        ClientSceneRenderer.render(graphics, blocks, renderBounds, x + 2, y + 2, w - 4, h - 4, subZoom, subYaw, subPitch, 0, null, List.of(), 0.0F, 0.0F, GUI_SCALE);
    }

    private List<SubSelection> connectedSubSelections(MainSelection owner, SubSelection seed) {
        List<SubSelection> connected = new ArrayList<>();
        connected.add(seed);
        boolean changed;
        do {
            changed = false;
            for (SubSelection candidate : owner.subSelections) {
                if (candidate.colorIndex != seed.colorIndex || connected.contains(candidate)) {
                    continue;
                }
                for (SubSelection existing : connected) {
                    if (candidate.bounds.intersectsStrict(existing.bounds)) {
                        connected.add(candidate);
                        changed = true;
                        break;
                    }
                }
            }
        } while (changed);
        return connected;
    }

    private SelectionBounds unionBounds(List<SubSelection> selections) {
        SelectionBounds bounds = selections.getFirst().bounds;
        for (int i = 1; i < selections.size(); i++) {
            bounds = bounds.union(selections.get(i).bounds);
        }
        return bounds;
    }

    private boolean containsAny(List<SubSelection> selections, String blockKey) {
        for (SubSelection selection : selections) {
            if (selection.bounds.containsKey(blockKey)) {
                return true;
            }
        }
        return false;
    }

    private void drawHoverTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (hoveredBlock == null || hoveredBlock.equals(activeBlock)) {
            return;
        }
        ClientSceneRenderer.SceneBlock sceneBlock = sceneBlockFor(hoveredBlock);
        if (sceneBlock == null) {
            return;
        }
        BlockAnnotation annotation = sceneBlock.owner().annotations.get(hoveredBlock);
        boolean hasInventory = !sceneBlock.block().inventory.isEmpty();
        boolean hasNote = annotation != null && !annotation.richText.isBlank();
        if (!hasInventory && !hasNote) {
            return;
        }
        int tooltipW = 220;
        int invRows = hasInventory ? 22 : 0;
        int noteRows = hasNote ? Math.max(16, font.wordWrapHeight(annotation.richText.asComponent(NSMConfig.NOTE_PREVIEW_CHARACTERS.get(), true), tooltipW - 16)) : 0;
        int tooltipH = 12 + invRows + noteRows + (hasInventory && hasNote ? 7 : 0);
        int x = Math.min(mouseX + 14, layoutWidth - tooltipW - 8);
        int y = Math.min(mouseY + 14, layoutHeight - tooltipH - 8);
        graphics.flush();
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 900.0F);
        graphics.fill(x, y, x + tooltipW, y + tooltipH, panelFill());
        graphics.renderOutline(x, y, tooltipW, tooltipH, outlineColor());
        int lineY = y + 7;
        if (hasInventory) {
            drawInventoryIcons(graphics, sceneBlock.block().inventory, x + 8, lineY, NSMConfig.CONTENT_PREVIEW_ITEMS.get());
            lineY += 22;
        }
        if (hasInventory && hasNote) {
            graphics.hLine(x + 8, x + tooltipW - 8, lineY, separatorColor());
            lineY += 6;
        }
        if (hasNote) {
            graphics.drawWordWrap(font, annotation.richText.asComponent(NSMConfig.NOTE_PREVIEW_CHARACTERS.get(), true), x + 8, lineY, tooltipW - 16, layerMode ? textColor() : 0xFF2F2213);
        }
        graphics.pose().popPose();
        graphics.flush();
    }

    private boolean drawButtonTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        Component tooltip = buttonTooltip(mouseX, mouseY);
        if (tooltip == null) {
            return false;
        }
        drawSimpleTooltip(graphics, tooltip, mouseX, mouseY);
        return true;
    }

    private void drawSimpleTooltip(GuiGraphics graphics, Component tooltip, int mouseX, int mouseY) {
        int tooltipW = font.width(tooltip) + 12;
        int tooltipH = font.lineHeight + 10;
        int x = Math.min(mouseX + 12, layoutWidth - tooltipW - 8);
        int y = Math.min(mouseY + 12, layoutHeight - tooltipH - 8);
        graphics.flush();
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 920.0F);
        graphics.fill(x, y, x + tooltipW, y + tooltipH, panelFill());
        graphics.renderOutline(x, y, tooltipW, tooltipH, outlineColor());
        graphics.drawString(font, tooltip, x + 6, y + 5, textColor(), false);
        graphics.pose().popPose();
        graphics.flush();
    }

    private Component buttonTooltip(double mouseX, double mouseY) {
        if (exportMenu) {
            String[] keys = {
                    "gui.neostructuremapper.tooltip.export_portable",
                    "gui.neostructuremapper.tooltip.export_ess",
                    "gui.neostructuremapper.tooltip.export_png"
            };
            for (int i = 0; i < keys.length; i++) {
                if (inRect(mouseX, mouseY, toolbarX + 36, toolbarY + 80 + i * 22, 128, 22)) {
                    return Component.translatable(keys[i]);
                }
            }
        }
        if (inRect(mouseX, mouseY, layerButtonX(), layerButtonY(), 28, 28)) {
            return Component.translatable("gui.neostructuremapper.tooltip.layer_mode");
        }
        if (inRect(mouseX, mouseY, toolbarX, toolbarY, 28, 28)) {
            return Component.translatable("gui.neostructuremapper.tooltip.select");
        }
        if (inRect(mouseX, mouseY, toolbarX, toolbarY + 40, 28, 28)) {
            return Component.translatable("gui.neostructuremapper.tooltip.delete");
        }
        if (inRect(mouseX, mouseY, toolbarX, toolbarY + 80, 28, 28)) {
            return Component.translatable("gui.neostructuremapper.tooltip.export");
        }
        if (inRect(mouseX, mouseY, toolbarX, toolbarY + 120, 28, 28)) {
            return Component.translatable("gui.neostructuremapper.tooltip.reset_view");
        }
        if (mode == Mode.SELECT) {
            for (int i = 0; i < SelectionAlgorithms.DYE_COLORS.length; i++) {
                int x = toolbarX - 6 + (i % 2) * 22;
                int y = toolbarY + 184 + (i / 2) * 22;
                if (inRect(mouseX, mouseY, x, y, 18, 18)) {
                    return Component.translatable("gui.neostructuremapper.tooltip.color");
                }
            }
        }
        if (activeBlock != null) {
            Component sideTooltip = sideButtonTooltip(mouseX, mouseY);
            if (sideTooltip != null) {
                return sideTooltip;
            }
        }
        return null;
    }

    private Component sideButtonTooltip(double mouseX, double mouseY) {
        if (inRect(mouseX, mouseY, sideX + sideW - 24, sideY + 6, 16, 16)) {
            return Component.translatable("gui.neostructuremapper.tooltip.close_panel");
        }
        for (int i = 0; i < SelectionAlgorithms.DYE_COLORS.length; i++) {
            if (inRect(mouseX, mouseY, sideColorX(i), sideColorY(i), 12, 12)) {
                return Component.translatable("gui.neostructuremapper.tooltip.color");
            }
        }
        int x = sideToolX();
        int by = sideToolY();
        if (inRect(mouseX, mouseY, x, by, 34, 16)) {
            return Component.translatable("gui.neostructuremapper.tooltip.bold");
        }
        if (inRect(mouseX, mouseY, x, by + 20, 34, 16)) {
            return Component.translatable("gui.neostructuremapper.tooltip.italic");
        }
        if (inRect(mouseX, mouseY, x, by + 44, 34, 16)) {
            return Component.translatable("gui.neostructuremapper.tooltip.pen");
        }
        if (inRect(mouseX, mouseY, x, by + 64, 34, 16)) {
            return Component.translatable("gui.neostructuremapper.tooltip.eraser");
        }
        if (inRect(mouseX, mouseY, x, clearGraffitiButtonY(), 34, 16)) {
            return Component.translatable(clearGraffitiConfirm ? "gui.neostructuremapper.tooltip.clear_graffiti_confirm" : "gui.neostructuremapper.tooltip.clear_graffiti");
        }
        return null;
    }

    private void drawInventoryIcons(GuiGraphics graphics, List<InventoryEntry> inventory, int x, int y, int limit) {
        int drawn = 0;
        int countColor = layerMode ? textColor() : 0xFF2F2213;
        for (InventoryEntry entry : inventory) {
            if (drawn >= limit) {
                graphics.drawString(font, "…", x + drawn * 38, y + 5, countColor, false);
                return;
            }
            ItemStack stack = entry.toStack();
            if (!stack.isEmpty()) {
                int iconX = x + drawn * 38;
                graphics.renderItem(stack, iconX, y);
                graphics.drawString(font, "x" + entry.count(), iconX + 17, y + 6, countColor, false);
                drawn++;
            }
        }
    }

    private boolean handleToolbarClick(double mouseX, double mouseY) {
        if (inRect(mouseX, mouseY, layerButtonX(), layerButtonY(), 28, 28)) {
            layerMode = !layerMode;
            layerFocusY = null;
            exportMenu = false;
            return true;
        }
        if (exportMenu) {
            String[] actions = {"export_portable", "export_ess", "export_png"};
            for (int i = 0; i < actions.length; i++) {
                if (inRect(mouseX, mouseY, toolbarX + 36, toolbarY + 80 + i * 22, 128, 22)) {
                    exportMenu = false;
                    if ("export_png".equals(actions[i])) {
                        showNotice(Component.translatable("message.neostructuremapper.exporting"), false);
                        pendingPngExportTicks = 2;
                    } else {
                        if ("export_ess".equals(actions[i])) {
                            showNotice(Component.translatable("message.neostructuremapper.exporting"), false);
                        }
                        sendSimpleAction(actions[i]);
                    }
                    return true;
                }
            }
        }
        if (inRect(mouseX, mouseY, toolbarX, toolbarY, 28, 28)) {
            mode = mode == Mode.SELECT ? Mode.NOTE : Mode.SELECT;
            exportMenu = false;
            return true;
        }
        if (inRect(mouseX, mouseY, toolbarX, toolbarY + 40, 28, 28)) {
            mode = mode == Mode.DELETE ? Mode.NOTE : Mode.DELETE;
            exportMenu = false;
            return true;
        }
        if (inRect(mouseX, mouseY, toolbarX, toolbarY + 80, 28, 28)) {
            exportMenu = !exportMenu;
            return true;
        }
        if (inRect(mouseX, mouseY, toolbarX, toolbarY + 120, 28, 28)) {
            resetView();
            exportMenu = false;
            return true;
        }
        if (mode == Mode.SELECT) {
            for (int i = 0; i < SelectionAlgorithms.DYE_COLORS.length; i++) {
                int x = toolbarX - 6 + (i % 2) * 22;
                int y = toolbarY + 184 + (i / 2) * 22;
                if (inRect(mouseX, mouseY, x, y, 18, 18)) {
                    selectedColorIndex = i;
                    return true;
                }
            }
        }
        return false;
    }

    private void resetView() {
        peeledLayers = 0;
        layerFocusY = null;
        mainZoom = 1.0F;
        mainYaw = 35.0F;
        mainPitch = 24.0F;
        mainPanX = 0.0F;
        mainPanY = 0.0F;
        subZoom = 0.9F;
        subYaw = 35.0F;
        subPitch = 24.0F;
    }

    private boolean handleSideClick(double mouseX, double mouseY, int button) {
        if (inRect(mouseX, mouseY, sideX + sideW - 24, sideY + 6, 16, 16)) {
            activeBlock = null;
            expandedSubId = null;
            subTagScroll = 0;
            clearGraffitiConfirm = false;
            init();
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inExpandedSubModel(mouseX, mouseY)) {
            rotatingSubModel = true;
            return true;
        }
        for (int i = 0; i < SelectionAlgorithms.DYE_COLORS.length; i++) {
            if (inRect(mouseX, mouseY, sideColorX(i), sideColorY(i), 12, 12)) {
                selectedColorIndex = i;
                clearGraffitiConfirm = false;
                return true;
            }
        }
        int x = sideToolX();
        int by = sideToolY();
        if (inRect(mouseX, mouseY, x, by, 34, 16)) {
            currentBold = !currentBold;
            clearGraffitiConfirm = false;
            return true;
        }
        if (inRect(mouseX, mouseY, x, by + 20, 34, 16)) {
            currentItalic = !currentItalic;
            clearGraffitiConfirm = false;
            return true;
        }
        if (inRect(mouseX, mouseY, x, by + 44, 34, 16)) {
            drawTool = drawTool == Tool.PEN ? Tool.TEXT : Tool.PEN;
            clearGraffitiConfirm = false;
            return true;
        }
        if (inRect(mouseX, mouseY, x, by + 64, 34, 16)) {
            drawTool = drawTool == Tool.ERASER ? Tool.TEXT : Tool.ERASER;
            clearGraffitiConfirm = false;
            return true;
        }
        if (inRect(mouseX, mouseY, x, clearGraffitiButtonY(), 34, 16)) {
            handleClearGraffitiClick();
            return true;
        }
        if (showBrushSlider() && inRect(mouseX, mouseY, brushSliderX() - 4, brushSliderY(), brushSliderW() + 8, brushSliderH())) {
            draggingBrushSlider = true;
            updateBrushSizeFromMouse(mouseX);
            clearGraffitiConfirm = false;
            return true;
        }
        if (inRect(mouseX, mouseY, noteX, noteY, noteW, noteH) && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            clearGraffitiConfirm = false;
            if (drawTool == Tool.TEXT) {
                noteCursor = cursorFromMouse(mouseX, mouseY);
                adoptStyleAtCursor();
            } else if (drawTool == Tool.ERASER) {
                erasingGraffiti = true;
                graffitiErased = eraseGraffitiAt(mouseX, mouseY);
            } else {
                activeStroke = new GraffitiStroke(SelectionAlgorithms.dyeColor(selectedColorIndex), brushSize);
                activeStroke.points.add(new GraffitiStroke.Point((float) ((mouseX - noteX) / noteW), (float) ((mouseY - noteY) / noteH)));
                activeAnnotation().graffiti.add(activeStroke);
            }
            return true;
        }
        boolean handledTag = handleTagClick(mouseX, mouseY, button);
        if (handledTag) {
            clearGraffitiConfirm = false;
        }
        return handledTag;
    }

    private boolean showBrushSlider() {
        return drawTool == Tool.PEN || drawTool == Tool.ERASER;
    }

    private void handleClearGraffitiClick() {
        if (!clearGraffitiConfirm) {
            clearGraffitiConfirm = true;
            return;
        }
        clearGraffitiConfirm = false;
        BlockAnnotation annotation = activeAnnotation();
        if (!annotation.graffiti.isEmpty()) {
            annotation.graffiti.clear();
            saveActiveAnnotation();
        }
    }

    private int brushSliderX() {
        return noteX + noteW + 6;
    }

    private int brushSliderY() {
        return sideToolY() + 116;
    }

    private int clearGraffitiButtonY() {
        return sideToolY() + 84;
    }

    private int brushSliderW() {
        return 44;
    }

    private int brushSliderH() {
        return 18;
    }

    private float noteLogicalScale() {
        return noteW / (float) NOTE_CANVAS_LOGICAL_WIDTH;
    }

    private float noteSourceScale() {
        return noteW / (float) NOTE_CANVAS_SOURCE_WIDTH;
    }

    private String brushSizeLabel() {
        return Math.abs(brushSize - Math.round(brushSize)) < 0.01F ? String.valueOf(Math.round(brushSize)) : String.format(java.util.Locale.ROOT, "%.1f", brushSize);
    }

    private void updateBrushSizeFromMouse(double mouseX) {
        float amount = (float) ((mouseX - brushSliderX()) / brushSliderW());
        amount = Math.max(0.0F, Math.min(1.0F, amount));
        brushSize = BRUSH_MIN_SIZE + amount * (BRUSH_MAX_SIZE - BRUSH_MIN_SIZE);
    }

    private boolean eraseGraffitiAt(double mouseX, double mouseY) {
        BlockAnnotation annotation = activeAnnotation();
        if (annotation.graffiti.isEmpty()) {
            return false;
        }
        double radius = Math.max(2.0D, brushSize * NOTE_CANVAS_RESOLUTION / 2.0D);
        double sourceX = (mouseX - noteX) / noteSourceScale();
        double sourceY = (mouseY - noteY) / noteSourceScale();
        List<GraffitiStroke> replacement = new ArrayList<>();
        boolean changed = false;
        for (GraffitiStroke stroke : annotation.graffiti) {
            List<GraffitiStroke.Point> run = new ArrayList<>();
            GraffitiStroke.Point previous = null;
            boolean previousErased = false;
            for (GraffitiStroke.Point point : stroke.points) {
                double threshold = radius + Math.max(1.0D, stroke.size * NOTE_CANVAS_RESOLUTION / 2.0D);
                boolean pointErased = distanceToPoint(sourceX, sourceY, point) <= threshold;
                boolean segmentErased = previous != null && distanceToSegment(sourceX, sourceY, previous, point) <= threshold;
                if (previous == null) {
                    if (!pointErased) {
                        run.add(point);
                    } else {
                        changed = true;
                    }
                } else if (pointErased || segmentErased) {
                    addStrokeCopy(replacement, stroke, run);
                    run = new ArrayList<>();
                    if (!pointErased) {
                        run.add(point);
                    }
                    changed = true;
                } else {
                    if (run.isEmpty() && !previousErased) {
                        run.add(previous);
                    }
                    run.add(point);
                }
                previous = point;
                previousErased = pointErased;
            }
            addStrokeCopy(replacement, stroke, run);
        }
        if (changed) {
            annotation.graffiti.clear();
            annotation.graffiti.addAll(replacement);
        }
        return changed;
    }

    private void addStrokeCopy(List<GraffitiStroke> strokes, GraffitiStroke source, List<GraffitiStroke.Point> points) {
        if (points.size() < 2) {
            return;
        }
        GraffitiStroke copy = new GraffitiStroke(source.color, source.size);
        copy.points.addAll(points);
        strokes.add(copy);
    }

    private double distanceToPoint(double mouseX, double mouseY, GraffitiStroke.Point point) {
        double dx = mouseX - point.x() * NOTE_CANVAS_SOURCE_WIDTH;
        double dy = mouseY - point.y() * NOTE_CANVAS_SOURCE_HEIGHT;
        return Math.sqrt(dx * dx + dy * dy);
    }

    private double distanceToSegment(double mouseX, double mouseY, GraffitiStroke.Point a, GraffitiStroke.Point b) {
        double ax = a.x() * NOTE_CANVAS_SOURCE_WIDTH;
        double ay = a.y() * NOTE_CANVAS_SOURCE_HEIGHT;
        double bx = b.x() * NOTE_CANVAS_SOURCE_WIDTH;
        double by = b.y() * NOTE_CANVAS_SOURCE_HEIGHT;
        double dx = bx - ax;
        double dy = by - ay;
        if (dx == 0.0D && dy == 0.0D) {
            return Math.sqrt((mouseX - ax) * (mouseX - ax) + (mouseY - ay) * (mouseY - ay));
        }
        double t = ((mouseX - ax) * dx + (mouseY - ay) * dy) / (dx * dx + dy * dy);
        t = Math.max(0.0D, Math.min(1.0D, t));
        double px = ax + t * dx;
        double py = ay + t * dy;
        double ex = mouseX - px;
        double ey = mouseY - py;
        return Math.sqrt(ex * ex + ey * ey);
    }

    private boolean handleTagClick(double mouseX, double mouseY, int button) {
        int x = subTagsX();
        int y = subTagsY();
        if (!inRect(mouseX, mouseY, x, y, subTagsViewportW(), subTagsViewportH())) {
            return false;
        }
        int tagY = y - subTagScroll;
        for (SubSelection subSelection : SelectionAlgorithms.subSelectionsAt(ownerFor(activeBlock), activeBlock)) {
            int labelW = Math.min(subTagsViewportW(), 94 + font.width(subTagLabel(subSelection)));
            if (inRect(mouseX, mouseY, x, tagY, labelW, 20)) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    renamingSub = subSelection.id;
                    return true;
                }
                expandedSubId = isSubTagExpanded(subSelection) ? null : subSelection.id;
                subTagScroll = clampSubTagScroll(subTagScroll);
                return true;
            }
            tagY += subTagHeight(subSelection);
        }
        return false;
    }

    private String subTagLabel(SubSelection subSelection) {
        return renamingSub != null && renamingSub == subSelection.id
                ? subSelection.name + "_"
                : tr("gui.neostructuremapper.title_with_id", subSelection.displayComponent(), subSelection.id);
    }

    private void handleModelRightClick(String blockKey) {
        if (mode == Mode.SELECT) {
            MainSelection owner = ownerFor(blockKey);
            if (subStart == null) {
                subStart = PositionKey.parse(blockKey);
                subStartOwnerId = owner.id;
            } else {
                if (!sameSubStartOwner(owner)) {
                    subStart = PositionKey.parse(blockKey);
                    subStartOwnerId = owner.id;
                    return;
                }
                SelectionBounds bounds = SelectionBounds.between(subStart, PositionKey.parse(blockKey));
                if (!owner.bounds.contains(bounds)) {
                    clearSubStart();
                    return;
                }
                JsonObject json = baseAction(owner);
                json.add("bounds", bounds.toJson());
                json.addProperty("colorIndex", selectedColorIndex);
                PacketDistributor.sendToServer(new DiagramActionPayload("add_sub", DiagramDataCodec.GSON.toJson(json)));
                owner.addSubSelection(bounds, selectedColorIndex, SelectionAlgorithms.dyeColor(selectedColorIndex));
                clearSubStart();
            }
        } else if (mode == Mode.DELETE) {
            MainSelection owner = ownerFor(blockKey);
            for (SubSelection subSelection : new ArrayList<>(owner.subSelections)) {
                if (subSelection.bounds.containsKey(blockKey)) {
                    JsonObject json = baseAction(owner);
                    json.addProperty("subId", subSelection.id);
                    PacketDistributor.sendToServer(new DiagramActionPayload("delete_sub", DiagramDataCodec.GSON.toJson(json)));
                    owner.subSelections.remove(subSelection);
                    if (expandedSubId != null && expandedSubId == subSelection.id) {
                        expandedSubId = null;
                    }
                    subTagScroll = clampSubTagScroll(subTagScroll);
                    return;
                }
            }
        } else {
            if (!blockKey.equals(activeBlock)) {
                expandedSubId = null;
                subTagScroll = 0;
                clearGraffitiConfirm = false;
            }
            activeBlock = blockKey;
            noteCursor = activeAnnotation().richText.length();
            adoptStyleAtCursor();
            init();
        }
    }

    private String findHoveredBlock(double mouseX, double mouseY) {
        if (!inRect(mouseX, mouseY, modelX, modelY, modelW, modelH)) {
            return null;
        }
        List<ClientSceneRenderer.SceneBlock> blocks = sceneBlocks();
        SelectionBounds bounds = ClientSceneRenderer.bounds(blocks, selection.bounds);
        Integer focusY = normalizedLayerFocusY(bounds);
        List<ClientSceneRenderer.ProjectedBlock> projected = layerMode
                ? ClientSceneRenderer.projectLayered(blocks, bounds, modelX + 4, modelY + 4, modelW - 8, modelH - 8, mainZoom, mainYaw, mainPitch, mainPanX, mainPanY, focusY)
                : ClientSceneRenderer.project(ClientSceneRenderer.pickableBlocks(blocks, peeledLayers), bounds, modelX + 4, modelY + 4, modelW - 8, modelH - 8, mainZoom, mainYaw, mainPitch, mainPanX, mainPanY);
        projected.sort(Comparator.comparingDouble(ClientSceneRenderer.ProjectedBlock::depth).reversed());
        int radius = layerMode
                ? ClientSceneRenderer.pickRadiusLayered(bounds, modelW - 8, modelH - 8, mainZoom, focusY)
                : ClientSceneRenderer.pickRadius(bounds, modelW - 8, modelH - 8, mainZoom);
        for (ClientSceneRenderer.ProjectedBlock block : projected) {
            if (Math.abs(mouseX - block.x()) <= radius && Math.abs(mouseY - block.y()) <= radius) {
                return block.sceneBlock().block().pos;
            }
        }
        return null;
    }

    private void focusLowerLayer() {
        SelectionBounds bounds = currentSceneBounds();
        Integer focusY = normalizedLayerFocusY(bounds);
        if (focusY == null) {
            layerFocusY = bounds.maxY();
        } else if (focusY <= bounds.minY()) {
            layerFocusY = null;
        } else {
            layerFocusY = focusY - 1;
        }
    }

    private void focusHigherLayer() {
        SelectionBounds bounds = currentSceneBounds();
        Integer focusY = normalizedLayerFocusY(bounds);
        if (focusY == null) {
            layerFocusY = bounds.minY();
        } else if (focusY >= bounds.maxY()) {
            layerFocusY = null;
        } else {
            layerFocusY = focusY + 1;
        }
    }

    private SelectionBounds currentSceneBounds() {
        return ClientSceneRenderer.bounds(sceneBlocks(), selection.bounds);
    }

    private Integer normalizedLayerFocusY(SelectionBounds bounds) {
        if (layerFocusY == null) {
            return null;
        }
        if (layerFocusY < bounds.minY() || layerFocusY > bounds.maxY()) {
            layerFocusY = null;
            return null;
        }
        return layerFocusY;
    }

    private boolean handleTextKey(int keyCode) {
        RichTextDocument document = activeAnnotation().richText;
        if (keyCode == GLFW.GLFW_KEY_LEFT) {
            noteCursor = Math.max(0, noteCursor - 1);
            adoptStyleAtCursor();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT) {
            noteCursor = Math.min(document.length(), noteCursor + 1);
            adoptStyleAtCursor();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_HOME) {
            noteCursor = 0;
            adoptStyleAtCursor();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_END) {
            noteCursor = document.length();
            adoptStyleAtCursor();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            if (document.removeBefore(noteCursor)) {
                noteCursor--;
                adoptStyleAtCursor();
                activeAnnotation().syncPlainText();
                saveActiveAnnotation();
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_DELETE) {
            if (document.removeAt(noteCursor)) {
                adoptStyleAtCursor();
                activeAnnotation().syncPlainText();
                saveActiveAnnotation();
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            document.insert(noteCursor, "\n", colorName(selectedColorIndex), currentBold, currentItalic);
            noteCursor++;
            activeAnnotation().syncPlainText();
            saveActiveAnnotation();
            return true;
        }
        return false;
    }

    private List<LaidGlyph> layoutNote() {
        List<LaidGlyph> result = new ArrayList<>();
        int x = NOTE_CANVAS_PADDING;
        int y = NOTE_CANVAS_PADDING;
        int lineHeight = font.lineHeight + 3;
        int maxX = NOTE_CANVAS_LOGICAL_WIDTH - NOTE_CANVAS_PADDING;
        List<RichTextDocument.Glyph> glyphs = activeAnnotation().richText.glyphs();
        for (int i = 0; i < glyphs.size(); i++) {
            RichTextDocument.Glyph glyph = glyphs.get(i);
            if (glyph.value() == '\n') {
                x = NOTE_CANVAS_PADDING;
                y += lineHeight;
                continue;
            }
            int glyphWidth = Math.max(1, font.width(String.valueOf(glyph.value())));
            if (x + glyphWidth > maxX) {
                x = NOTE_CANVAS_PADDING;
                y += lineHeight;
            }
            if (y + font.lineHeight <= NOTE_CANVAS_LOGICAL_HEIGHT - 4) {
                result.add(new LaidGlyph(i, glyph, x, y, glyphWidth));
            }
            x += glyphWidth;
        }
        return result;
    }

    private CursorPos cursorPosition(int index) {
        int x = NOTE_CANVAS_PADDING;
        int y = NOTE_CANVAS_PADDING;
        int lineHeight = font.lineHeight + 3;
        int maxX = NOTE_CANVAS_LOGICAL_WIDTH - NOTE_CANVAS_PADDING;
        List<RichTextDocument.Glyph> glyphs = activeAnnotation().richText.glyphs();
        for (int i = 0; i < glyphs.size() && i < index; i++) {
            RichTextDocument.Glyph glyph = glyphs.get(i);
            if (glyph.value() == '\n') {
                x = NOTE_CANVAS_PADDING;
                y += lineHeight;
                continue;
            }
            int glyphWidth = Math.max(1, font.width(String.valueOf(glyph.value())));
            if (x + glyphWidth > maxX) {
                x = NOTE_CANVAS_PADDING;
                y += lineHeight;
            }
            x += glyphWidth;
        }
        return new CursorPos(x, Math.min(y, NOTE_CANVAS_LOGICAL_HEIGHT - font.lineHeight - 4));
    }

    private int cursorFromMouse(double mouseX, double mouseY) {
        List<LaidGlyph> glyphs = layoutNote();
        if (glyphs.isEmpty()) {
            return 0;
        }
        float scale = noteLogicalScale();
        double sourceX = (mouseX - noteX) / scale;
        double sourceY = (mouseY - noteY) / scale;
        int lineHeight = font.lineHeight + 3;
        int targetLineY = NOTE_CANVAS_PADDING + Math.max(0, (int) ((sourceY - NOTE_CANVAS_PADDING) / lineHeight)) * lineHeight;
        int best = activeAnnotation().richText.length();
        for (LaidGlyph glyph : glyphs) {
            if (Math.abs(glyph.y - targetLineY) <= lineHeight / 2) {
                if (sourceX < glyph.x + glyph.width / 2.0D) {
                    return glyph.index;
                }
                best = glyph.index + 1;
            }
        }
        return Math.max(0, Math.min(activeAnnotation().richText.length(), best));
    }

    private void adoptStyleAtCursor() {
        List<RichTextDocument.Glyph> glyphs = activeAnnotation().richText.glyphs();
        int styleIndex = Math.min(Math.max(0, noteCursor - 1), glyphs.size() - 1);
        if (styleIndex < 0) {
            return;
        }
        RichTextDocument.Glyph glyph = glyphs.get(styleIndex);
        for (int i = 0; i < SelectionAlgorithms.DYE_COLORS.length; i++) {
            if (colorName(i).equals(glyph.color())) {
                selectedColorIndex = i;
                break;
            }
        }
        currentBold = glyph.bold();
        currentItalic = glyph.italic();
    }

    private void saveActiveAnnotation() {
        if (activeBlock == null) {
            return;
        }
        MainSelection owner = ownerFor(activeBlock);
        BlockAnnotation annotation = activeAnnotation();
        annotation.removeInvisibleGraffiti();
        JsonObject json = baseAction(owner);
        json.add("annotation", annotation.toJson());
        PacketDistributor.sendToServer(new DiagramActionPayload("update_block", DiagramDataCodec.GSON.toJson(json)));
    }

    private BlockAnnotation activeAnnotation() {
        return ownerFor(activeBlock).annotationFor(activeBlock);
    }

    private MainSelection ownerFor(String blockKey) {
        ClientSceneRenderer.SceneBlock sceneBlock = sceneBlockFor(blockKey);
        return sceneBlock == null ? selection : sceneBlock.owner();
    }

    private ClientSceneRenderer.SceneBlock sceneBlockFor(String blockKey) {
        for (ClientSceneRenderer.SceneBlock block : sceneBlocks()) {
            if (block.block().pos.equals(blockKey)) {
                return block;
            }
        }
        return null;
    }

    private List<ClientSceneRenderer.SceneBlock> sceneBlocks() {
        return ClientSceneRenderer.collect(selection, contextDatabase, portable);
    }

    private boolean sameSubStartOwner(MainSelection owner) {
        return subStartOwnerId != null && subStartOwnerId == owner.id;
    }

    private void clearSubStart() {
        subStart = null;
        subStartOwnerId = null;
    }

    private List<SavedBlock> savedBlocks() {
        List<SavedBlock> saved = new ArrayList<>();
        for (ClientSceneRenderer.SceneBlock block : sceneBlocks()) {
            saved.add(block.block());
        }
        return saved;
    }

    private JsonObject baseAction(MainSelection owner) {
        JsonObject json = new JsonObject();
        json.addProperty("portable", portable);
        json.addProperty("sourceId", portable ? sourceId : owner.id);
        json.addProperty("selectedSlot", selectedSlot);
        return json;
    }

    private void sendSimpleAction(String action) {
        PacketDistributor.sendToServer(new DiagramActionPayload(action, DiagramDataCodec.GSON.toJson(baseAction(selection))));
    }

    private void exportPngClientSide() {
        try {
            Path path = ClientPngExporter.export(selection, contextDatabase, portable, mainYaw, mainPitch, peeledLayers, layerMode);
            String pathText = path.toAbsolutePath().normalize().toString();
            Component message = Component.translatable("message.neostructuremapper.png_exported", pathText);
            Minecraft.getInstance().player.displayClientMessage(message, true);
            showNotice(message, false);
            openExportFolder(pathText);
        } catch (IOException | RuntimeException ex) {
            Component message = Component.translatable("message.neostructuremapper.png_export_failed", String.valueOf(ex.getMessage()));
            Minecraft.getInstance().player.displayClientMessage(message, true);
            showNotice(message, true);
        }
    }

    public void openExportFolder(String pathText) {
        try {
            Path exportDirectory = SelectionStorage.exportDirectory().toAbsolutePath().normalize();
            Path path = Path.of(pathText).toAbsolutePath().normalize();
            if (!path.startsWith(exportDirectory)) {
                return;
            }
            Path directory = Files.isDirectory(path) ? path : path.getParent();
            if (directory != null) {
                Util.getPlatform().openPath(directory);
            }
        } catch (RuntimeException ignored) {
        }
    }

    private boolean handleRenameMainKey(int keyCode) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            selection.name = renamingMain == null || renamingMain.isBlank() ? selection.name : renamingMain;
            JsonObject json = baseAction(selection);
            json.addProperty("name", selection.name);
            PacketDistributor.sendToServer(new DiagramActionPayload("rename_main", DiagramDataCodec.GSON.toJson(json)));
            renamingMain = null;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE && renamingMain != null && !renamingMain.isEmpty()) {
            renamingMain = renamingMain.substring(0, renamingMain.length() - 1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            renamingMain = null;
            return true;
        }
        return true;
    }

    private boolean handleRenameSubKey(int keyCode) {
        SubSelection subSelection = subById(renamingSub);
        if (subSelection == null) {
            renamingSub = null;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            JsonObject json = baseAction(ownerFor(activeBlock));
            json.addProperty("subId", subSelection.id);
            json.addProperty("name", subSelection.name);
            PacketDistributor.sendToServer(new DiagramActionPayload("rename_sub", DiagramDataCodec.GSON.toJson(json)));
            renamingSub = null;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !subSelection.name.isEmpty()) {
            subSelection.name = subSelection.name.substring(0, subSelection.name.length() - 1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            renamingSub = null;
            return true;
        }
        return true;
    }

    private SubSelection subById(Integer id) {
        if (id == null || activeBlock == null) {
            return null;
        }
        for (SubSelection subSelection : ownerFor(activeBlock).subSelections) {
            if (subSelection.id == id) {
                return subSelection;
            }
        }
        return null;
    }

    private String colorName(int index) {
        ChatFormatting[] colors = {
                ChatFormatting.WHITE, ChatFormatting.GOLD, ChatFormatting.LIGHT_PURPLE, ChatFormatting.AQUA,
                ChatFormatting.YELLOW, ChatFormatting.GREEN, ChatFormatting.RED, ChatFormatting.DARK_GRAY,
                ChatFormatting.GRAY, ChatFormatting.DARK_AQUA, ChatFormatting.DARK_PURPLE, ChatFormatting.BLUE,
                ChatFormatting.DARK_RED, ChatFormatting.DARK_GREEN, ChatFormatting.RED, ChatFormatting.BLACK
        };
        return colors[Math.floorMod(index, colors.length)].getName();
    }

    private void drawThickLine(GuiGraphics graphics, int ax, int ay, int bx, int by, int thickness, int color) {
        int steps = Math.max(Math.abs(bx - ax), Math.abs(by - ay));
        if (steps <= 0) {
            graphics.fill(ax, ay, ax + thickness, ay + thickness, color);
            return;
        }
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            int x = Math.round(ax + (bx - ax) * t);
            int y = Math.round(ay + (by - ay) * t);
            graphics.fill(x - thickness / 2, y - thickness / 2, x + thickness / 2 + 1, y + thickness / 2 + 1, color);
        }
    }

    private boolean inRect(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private enum Mode {
        NOTE,
        SELECT,
        DELETE
    }

    private enum Tool {
        TEXT,
        PEN,
        ERASER
    }

    private enum Icon {
        SELECT,
        DELETE,
        EXPORT,
        PEN,
        ERASER,
        LAYERS,
        RESET
    }

    private record LaidGlyph(int index, RichTextDocument.Glyph glyph, int x, int y, int width) {
    }

    private record CursorPos(int x, int y) {
    }
}
