package com.neostructuremapper.client;

import com.google.gson.JsonObject;
import com.neostructuremapper.NSMConfig;
import com.neostructuremapper.data.BlockAnnotation;
import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.data.GraffitiStroke;
import com.neostructuremapper.data.InventoryEntry;
import com.neostructuremapper.data.MainSelection;
import com.neostructuremapper.data.PositionKey;
import com.neostructuremapper.data.SavedBlock;
import com.neostructuremapper.data.SelectionAlgorithms;
import com.neostructuremapper.data.SelectionBounds;
import com.neostructuremapper.data.SubSelection;
import com.neostructuremapper.network.payload.DiagramActionPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class DiagramScreen extends Screen {
    private final boolean portable;
    private final int sourceId;
    private final int selectedSlot;
    private MainSelection selection;
    private int onionLayer;
    private float zoom = 1.0F;
    private float rotation;
    private boolean draggingModel;
    private double lastMouseX;
    private String hoveredBlock;
    private String activeBlock;
    private Mode mode = Mode.NOTE;
    private int selectedColorIndex = 0;
    private BlockPos subStart;
    private Tool drawTool = Tool.TEXT;
    private float brushSize = 4.0F;
    private GraffitiStroke activeStroke;
    private String renamingMain = null;
    private Integer renamingSub = null;
    private boolean tagExpanded;
    private boolean exportMenu;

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

    public DiagramScreen(MainSelection selection, boolean portable, int sourceId, int selectedSlot) {
        super(Component.translatable("screen.neostructuremapper.diagram"));
        this.selection = selection;
        this.portable = portable;
        this.sourceId = sourceId;
        this.selectedSlot = selectedSlot;
    }

    @Override
    protected void init() {
        modelX = 68;
        modelY = 44;
        modelW = activeBlock == null ? width - 112 : Math.max(260, width - 432);
        modelH = height - 92;
        sideX = modelX + modelW + 12;
        sideY = 44;
        sideW = width - sideX - 24;
        sideH = height - 68;
        noteX = sideX + 14;
        noteY = sideY + 34;
        noteW = sideW - 78;
        noteH = Math.max(118, sideH / 2);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(0, 0, width, height, 0xFFEADDBF);
        drawGrid(graphics);
        hoveredBlock = findHoveredBlock(mouseX, mouseY);
        drawToolbar(graphics, mouseX, mouseY);
        drawExportMenu(graphics);
        drawTopBar(graphics);
        drawModel(graphics, mouseX, mouseY);
        drawFooter(graphics);
        if (activeBlock != null) {
            drawSidePanel(graphics, mouseX, mouseY);
        }
        if (hoveredBlock != null && activeBlock == null) {
            drawHoverTooltip(graphics, mouseX, mouseY, hoveredBlock);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        lastMouseX = mouseX;
        if (handleToolbarClick(mouseX, mouseY)) {
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && inRect(mouseX, mouseY, modelX, 14, modelW, 24)) {
            renamingMain = selection.name;
            return true;
        }
        if (activeBlock != null && handleSideClick(mouseX, mouseY, button)) {
            return true;
        }
        if (hoveredBlock != null && inRect(mouseX, mouseY, modelX, modelY, modelW, modelH)) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                draggingModel = true;
                return true;
            }
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                handleModelRightClick(hoveredBlock);
                return true;
            }
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inRect(mouseX, mouseY, modelX, modelY, modelW, modelH)) {
            draggingModel = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingModel && button == GLFW.GLFW_MOUSE_BUTTON_LEFT && activeStroke == null) {
            rotation += (float) (mouseX - lastMouseX) * 0.02F;
            lastMouseX = mouseX;
            return true;
        }
        if (activeBlock != null && activeStroke != null && inRect(mouseX, mouseY, noteX, noteY, noteW, noteH)) {
            activeStroke.points.add(new GraffitiStroke.Point((float) ((mouseX - noteX) / noteW), (float) ((mouseY - noteY) / noteH)));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingModel = false;
        if (activeStroke != null) {
            saveActiveAnnotation();
            activeStroke = null;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (inRect(mouseX, mouseY, modelX, modelY, modelW, modelH)) {
            zoom = Math.max(0.35F, Math.min(3.0F, zoom + (float) scrollY * 0.08F));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && activeBlock != null) {
            activeBlock = null;
            renamingSub = null;
            init();
            return true;
        }
        if (renamingMain != null) {
            return handleRenameMainKey(keyCode);
        }
        if (renamingSub != null) {
            return handleRenameSubKey(keyCode);
        }
        if (activeBlock != null && drawTool == Tool.TEXT) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                BlockAnnotation annotation = activeAnnotation();
                if (!annotation.note.isEmpty()) {
                    annotation.note = annotation.note.substring(0, annotation.note.length() - 1);
                    saveActiveAnnotation();
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                activeAnnotation().note += "\n";
                saveActiveAnnotation();
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_MINUS) {
            onionLayer = Math.min(SelectionAlgorithms.maxDepth(SelectionAlgorithms.shellDepths(selection.blocks.values())), onionLayer + 1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_EQUAL) {
            onionLayer = Math.max(0, onionLayer - 1);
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
            activeAnnotation().note += codePoint;
            saveActiveAnnotation();
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void drawGrid(GuiGraphics graphics) {
        for (int x = 0; x < width; x += 24) {
            graphics.vLine(x, 0, height, 0x18A98755);
        }
        for (int y = 0; y < height; y += 24) {
            graphics.hLine(0, width, y, 0x18A98755);
        }
    }

    private void drawTopBar(GuiGraphics graphics) {
        graphics.fill(modelX, 14, modelX + modelW, 38, 0xF6F4E3C6);
        graphics.fill(modelX, 38, modelX + modelW, 40, 0xFF7B5A2E);
        String title = renamingMain == null ? selection.displayName() + " (#" + selection.id + ")" : "重命名：" + renamingMain + "_";
        graphics.drawCenteredString(font, title, modelX + modelW / 2, 22, 0xFF4C3218);
    }

    private void drawToolbar(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.fill(14, 44, 58, 178, 0xF6F4E3C6);
        drawToolButton(graphics, 20, 52, "选", mode == Mode.SELECT);
        drawToolButton(graphics, 20, 92, "清", mode == Mode.DELETE);
        drawToolButton(graphics, 20, 132, "导", exportMenu);
        if (mode == Mode.SELECT) {
            for (int i = 0; i < SelectionAlgorithms.DYE_COLORS.length; i++) {
                int x = 14 + (i % 2) * 22;
                int y = 190 + (i / 2) * 22;
                graphics.fill(x, y, x + 18, y + 18, SelectionAlgorithms.DYE_COLORS[i]);
                if (i == selectedColorIndex) {
                    graphics.renderOutline(x - 1, y - 1, 20, 20, 0xFF111111);
                }
            }
        }
    }

    private void drawToolButton(GuiGraphics graphics, int x, int y, String label, boolean selected) {
        graphics.fill(x, y, x + 28, y + 28, selected ? 0xFFFFD37A : 0xFFE7D2A7);
        graphics.renderOutline(x, y, 28, 28, 0xFF7B5A2E);
        graphics.drawCenteredString(font, label, x + 14, y + 10, 0xFF3C2814);
    }

    private void drawExportMenu(GuiGraphics graphics) {
        if (!exportMenu) {
            return;
        }
        String[] labels = {"便携图解", "ESS 文件", "PNG 图像"};
        int x = 58;
        int y = 132;
        int w = 86;
        graphics.fill(x, y, x + w, y + labels.length * 22 + 6, 0xF8F4E3C6);
        graphics.renderOutline(x, y, w, labels.length * 22 + 6, 0xFF7B5A2E);
        for (int i = 0; i < labels.length; i++) {
            graphics.drawString(font, labels[i], x + 8, y + 8 + i * 22, 0xFF3C2814, false);
        }
    }

    private void drawModel(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.fill(modelX, modelY, modelX + modelW, modelY + modelH, 0xC8F9EED3);
        graphics.renderOutline(modelX, modelY, modelW, modelH, 0xFF7B5A2E);
        Map<String, Integer> depths = SelectionAlgorithms.shellDepths(selection.blocks.values());
        List<ProjectedBlock> projected = projectedBlocks();
        for (ProjectedBlock block : projected) {
            int depth = depths.getOrDefault(block.block.pos, 0);
            if (depth < onionLayer) {
                drawIsoDiamond(graphics, block, 0x55FFFFFF | (block.block.color & 0x00FFFFFF), false);
                continue;
            }
            if (depth == onionLayer || onionLayer == 0) {
                drawIsoDiamond(graphics, block, block.block.color, block.block.pos.equals(hoveredBlock) || block.block.pos.equals(activeBlock));
            }
        }
        for (SubSelection subSelection : selection.subSelections) {
            drawSubSelectionOverlay(graphics, subSelection);
        }
        if (mode == Mode.SELECT && subStart != null && hoveredBlock != null) {
            drawBoundsOverlay(graphics, SelectionBounds.between(subStart, PositionKey.parse(hoveredBlock)), SelectionAlgorithms.dyeColor(selectedColorIndex));
        }
    }

    private void drawIsoDiamond(GuiGraphics graphics, ProjectedBlock projected, int argb, boolean highlight) {
        int size = Math.max(4, Math.round(8 * zoom));
        int color = ((argb >>> 24) == 0 ? 0xFF000000 : (argb & 0xFF000000)) | (argb & 0x00FFFFFF);
        graphics.fill(projected.x - size, projected.y - size / 2, projected.x + size, projected.y + size / 2, color);
        graphics.renderOutline(projected.x - size, projected.y - size / 2, size * 2, size, highlight ? 0xFFFFFFFF : 0xAA2B2114);
    }

    private void drawSubSelectionOverlay(GuiGraphics graphics, SubSelection subSelection) {
        drawBoundsOverlay(graphics, subSelection.bounds, subSelection.colorArgb);
    }

    private void drawBoundsOverlay(GuiGraphics graphics, SelectionBounds bounds, int argb) {
        List<ProjectedBlock> points = new ArrayList<>();
        for (ProjectedBlock block : projectedBlocks()) {
            if (bounds.containsKey(block.block.pos)) {
                points.add(block);
            }
        }
        if (points.isEmpty()) {
            return;
        }
        int minX = points.stream().mapToInt(p -> p.x).min().orElse(modelX);
        int maxX = points.stream().mapToInt(p -> p.x).max().orElse(modelX);
        int minY = points.stream().mapToInt(p -> p.y).min().orElse(modelY);
        int maxY = points.stream().mapToInt(p -> p.y).max().orElse(modelY);
        graphics.renderOutline(minX - 12, minY - 10, maxX - minX + 24, maxY - minY + 20, 0xFF000000 | (argb & 0x00FFFFFF));
    }

    private void drawFooter(GuiGraphics graphics) {
        String keys = "左键拖拽旋转 | 滚轮缩放 | -/= 洋葱层级 | 右键方块编辑 | ESC 关闭二级菜单";
        graphics.fill(modelX, height - 38, modelX + modelW, height - 16, 0xDDF4E3C6);
        graphics.drawString(font, keys, modelX + 8, height - 31, 0xFF4C3218, false);
    }

    private void drawSidePanel(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.fill(sideX, sideY, sideX + sideW, sideY + sideH, 0xF8F4E3C6);
        graphics.renderOutline(sideX, sideY, sideW, sideH, 0xFF7B5A2E);
        graphics.drawString(font, "方块 " + activeBlock, sideX + 12, sideY + 12, 0xFF4C3218, false);
        graphics.fill(sideX + sideW - 24, sideY + 6, sideX + sideW - 8, sideY + 22, 0xFFE7B6A3);
        graphics.drawCenteredString(font, "X", sideX + sideW - 16, sideY + 10, 0xFF3C1812);
        drawNoteEditor(graphics);
        drawColorAndBrushBar(graphics);
        drawSubTags(graphics);
    }

    private void drawNoteEditor(GuiGraphics graphics) {
        graphics.fill(noteX, noteY, noteX + noteW, noteY + noteH, 0xFFFFFAEF);
        graphics.renderOutline(noteX, noteY, noteW, noteH, 0xFF9B7540);
        BlockAnnotation annotation = activeAnnotation();
        int color = colorValue(annotation.textColor);
        int y = noteY + 8;
        for (String line : SelectionAlgorithms.wrappedLines(annotation.note, Math.max(8, noteW / 7))) {
            graphics.drawString(font, (annotation.bold ? "§l" : "") + (annotation.italic ? "§o" : "") + line, noteX + 8, y, color, false);
            y += 11;
        }
        if (drawTool == Tool.TEXT) {
            graphics.drawString(font, "_", noteX + 8 + (annotation.note.length() % Math.max(8, noteW / 7)) * 6, Math.min(noteY + noteH - 14, y), color, false);
        }
        for (GraffitiStroke stroke : annotation.graffiti) {
            for (int i = 1; i < stroke.points.size(); i++) {
                GraffitiStroke.Point a = stroke.points.get(i - 1);
                GraffitiStroke.Point b = stroke.points.get(i);
                int ax = noteX + Math.round(a.x() * noteW);
                int ay = noteY + Math.round(a.y() * noteH);
                int bx = noteX + Math.round(b.x() * noteW);
                int by = noteY + Math.round(b.y() * noteH);
                drawThickLine(graphics, ax, ay, bx, by, Math.max(1, Math.round(stroke.size)), stroke.color);
            }
        }
    }

    private void drawColorAndBrushBar(GuiGraphics graphics) {
        int x = sideX + sideW - 54;
        int y = noteY;
        for (int i = 0; i < SelectionAlgorithms.DYE_COLORS.length; i++) {
            graphics.fill(x, y + i * 14, x + 12, y + i * 14 + 12, SelectionAlgorithms.DYE_COLORS[i]);
            if (i == selectedColorIndex) {
                graphics.renderOutline(x - 1, y + i * 14 - 1, 14, 14, 0xFF111111);
            }
        }
        int by = y + 234;
        drawMiniButton(graphics, x - 10, by, 34, 16, "B", activeAnnotation().bold);
        drawMiniButton(graphics, x - 10, by + 20, 34, 16, "I", activeAnnotation().italic);
        drawMiniButton(graphics, x - 10, by + 44, 34, 16, "笔", drawTool == Tool.PEN);
        drawMiniButton(graphics, x - 10, by + 64, 34, 16, "擦", drawTool == Tool.ERASER);
        graphics.drawString(font, "粗 " + Math.round(brushSize), x - 12, by + 88, 0xFF4C3218, false);
    }

    private void drawMiniButton(GuiGraphics graphics, int x, int y, int w, int h, String label, boolean selected) {
        graphics.fill(x, y, x + w, y + h, selected ? 0xFFFFD37A : 0xFFE7D2A7);
        graphics.renderOutline(x, y, w, h, 0xFF7B5A2E);
        graphics.drawCenteredString(font, label, x + w / 2, y + 5, 0xFF3C2814);
    }

    private void drawSubTags(GuiGraphics graphics) {
        int x = sideX + 14;
        int y = noteY + noteH + 18;
        graphics.drawString(font, "子选区标签", x, y - 12, 0xFF4C3218, false);
        List<SubSelection> tags = SelectionAlgorithms.subSelectionsAt(selection, activeBlock);
        if (tags.isEmpty()) {
            graphics.drawString(font, "该方块不在任何子选区内", x, y + 4, 0xFF6B5533, false);
            return;
        }
        int tagY = y;
        for (SubSelection subSelection : tags) {
            int labelW = Math.min(sideW - 42, 94 + font.width(subSelection.name));
            graphics.fill(x, tagY, x + labelW, tagY + 20, 0x33000000 | (subSelection.colorArgb & 0x00FFFFFF));
            graphics.renderOutline(x, tagY, labelW, 20, 0xFF000000 | (subSelection.colorArgb & 0x00FFFFFF));
            String label = renamingSub != null && renamingSub == subSelection.id ? subSelection.name + "_" : subSelection.name + " (#" + subSelection.id + ")";
            graphics.drawString(font, label, x + 6, tagY + 6, 0xFF2F2213, false);
            if (tagExpanded) {
                drawSubModel(graphics, subSelection, x + 8, tagY + 28, labelW - 16, 80);
                tagY += 116;
            } else {
                tagY += 24;
            }
        }
    }

    private void drawSubModel(GuiGraphics graphics, SubSelection subSelection, int x, int y, int w, int h) {
        graphics.fill(x, y, x + w, y + h, 0x66FFFFFF);
        graphics.renderOutline(x, y, w, h, 0xFF7B5A2E);
        for (ProjectedBlock block : projectedBlocks()) {
            if (subSelection.bounds.containsKey(block.block.pos)) {
                int px = x + (block.x - modelX) * w / Math.max(1, modelW);
                int py = y + (block.y - modelY) * h / Math.max(1, modelH);
                graphics.fill(px - 2, py - 2, px + 3, py + 3, block.block.color);
            }
        }
    }

    private void drawHoverTooltip(GuiGraphics graphics, int mouseX, int mouseY, String blockKey) {
        List<Component> lines = new ArrayList<>();
        SavedBlock block = selection.blocks.get(blockKey);
        BlockAnnotation annotation = selection.annotations.get(blockKey);
        if (block != null && !block.inventory.isEmpty()) {
            lines.add(Component.literal(previewInventory(block.inventory)));
        }
        if (annotation != null && !annotation.note.isBlank()) {
            if (!lines.isEmpty()) {
                lines.add(Component.literal("────────"));
            }
            lines.add(Component.literal(SelectionAlgorithms.shorten(annotation.note.replace('\n', ' '), NSMConfig.NOTE_PREVIEW_CHARACTERS.get())));
        }
        if (lines.isEmpty()) {
            lines.add(Component.literal(blockKey));
        }
        graphics.renderComponentTooltip(font, lines, mouseX + 12, mouseY + 12);
    }

    private boolean handleToolbarClick(double mouseX, double mouseY) {
        if (exportMenu) {
            String[] actions = {"export_portable", "export_ess", "export_png"};
            for (int i = 0; i < actions.length; i++) {
                if (inRect(mouseX, mouseY, 58, 132 + i * 22, 86, 22)) {
                    exportMenu = false;
                    sendSimpleAction(actions[i]);
                    return true;
                }
            }
        }
        if (inRect(mouseX, mouseY, 20, 52, 28, 28)) {
            mode = mode == Mode.SELECT ? Mode.NOTE : Mode.SELECT;
            exportMenu = false;
            return true;
        }
        if (inRect(mouseX, mouseY, 20, 92, 28, 28)) {
            mode = mode == Mode.DELETE ? Mode.NOTE : Mode.DELETE;
            exportMenu = false;
            return true;
        }
        if (inRect(mouseX, mouseY, 20, 132, 28, 28)) {
            exportMenu = !exportMenu;
            return true;
        }
        if (mode == Mode.SELECT) {
            for (int i = 0; i < SelectionAlgorithms.DYE_COLORS.length; i++) {
                int x = 14 + (i % 2) * 22;
                int y = 190 + (i / 2) * 22;
                if (inRect(mouseX, mouseY, x, y, 18, 18)) {
                    selectedColorIndex = i;
                    return true;
                }
            }
        }
        return false;
    }

    private boolean handleSideClick(double mouseX, double mouseY, int button) {
        if (inRect(mouseX, mouseY, sideX + sideW - 24, sideY + 6, 16, 16)) {
            activeBlock = null;
            init();
            return true;
        }
        int colorX = sideX + sideW - 54;
        for (int i = 0; i < SelectionAlgorithms.DYE_COLORS.length; i++) {
            if (inRect(mouseX, mouseY, colorX, noteY + i * 14, 12, 12)) {
                selectedColorIndex = i;
                BlockAnnotation annotation = activeAnnotation();
                annotation.textColor = colorName(i);
                saveActiveAnnotation();
                return true;
            }
        }
        int by = noteY + 234;
        if (inRect(mouseX, mouseY, colorX - 10, by, 34, 16)) {
            activeAnnotation().bold = !activeAnnotation().bold;
            saveActiveAnnotation();
            return true;
        }
        if (inRect(mouseX, mouseY, colorX - 10, by + 20, 34, 16)) {
            activeAnnotation().italic = !activeAnnotation().italic;
            saveActiveAnnotation();
            return true;
        }
        if (inRect(mouseX, mouseY, colorX - 10, by + 44, 34, 16)) {
            drawTool = drawTool == Tool.PEN ? Tool.TEXT : Tool.PEN;
            return true;
        }
        if (inRect(mouseX, mouseY, colorX - 10, by + 64, 34, 16)) {
            drawTool = drawTool == Tool.ERASER ? Tool.TEXT : Tool.ERASER;
            return true;
        }
        if (drawTool != Tool.TEXT && inRect(mouseX, mouseY, noteX, noteY, noteW, noteH) && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (drawTool == Tool.ERASER) {
                activeAnnotation().graffiti.clear();
                saveActiveAnnotation();
            } else {
                activeStroke = new GraffitiStroke(SelectionAlgorithms.dyeColor(selectedColorIndex), brushSize);
                activeStroke.points.add(new GraffitiStroke.Point((float) ((mouseX - noteX) / noteW), (float) ((mouseY - noteY) / noteH)));
                activeAnnotation().graffiti.add(activeStroke);
            }
            return true;
        }
        return handleTagClick(mouseX, mouseY, button);
    }

    private boolean handleTagClick(double mouseX, double mouseY, int button) {
        int x = sideX + 14;
        int y = noteY + noteH + 18;
        int tagY = y;
        for (SubSelection subSelection : SelectionAlgorithms.subSelectionsAt(selection, activeBlock)) {
            int labelW = Math.min(sideW - 42, 94 + font.width(subSelection.name));
            if (inRect(mouseX, mouseY, x, tagY, labelW, 20)) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    renamingSub = subSelection.id;
                    return true;
                }
                tagExpanded = !tagExpanded;
                return true;
            }
            tagY += tagExpanded ? 116 : 24;
        }
        return false;
    }

    private void handleModelRightClick(String blockKey) {
        if (mode == Mode.SELECT) {
            if (subStart == null) {
                subStart = PositionKey.parse(blockKey);
            } else {
                JsonObject json = baseAction();
                json.add("bounds", SelectionBounds.between(subStart, PositionKey.parse(blockKey)).toJson());
                json.addProperty("colorIndex", selectedColorIndex);
                PacketDistributor.sendToServer(new DiagramActionPayload("add_sub", DiagramDataCodec.GSON.toJson(json)));
                selection.addOrMergeSubSelection(SelectionBounds.between(subStart, PositionKey.parse(blockKey)), selectedColorIndex, SelectionAlgorithms.dyeColor(selectedColorIndex));
                subStart = null;
            }
        } else if (mode == Mode.DELETE) {
            for (SubSelection subSelection : new ArrayList<>(selection.subSelections)) {
                if (subSelection.bounds.containsKey(blockKey)) {
                    JsonObject json = baseAction();
                    json.addProperty("subId", subSelection.id);
                    PacketDistributor.sendToServer(new DiagramActionPayload("delete_sub", DiagramDataCodec.GSON.toJson(json)));
                    selection.subSelections.remove(subSelection);
                    return;
                }
            }
        } else {
            activeBlock = blockKey;
            init();
        }
    }

    private String findHoveredBlock(double mouseX, double mouseY) {
        if (!inRect(mouseX, mouseY, modelX, modelY, modelW, modelH)) {
            return null;
        }
        List<ProjectedBlock> projected = projectedBlocks();
        projected.sort(Comparator.comparingInt(p -> -p.y));
        int radius = Math.max(6, Math.round(10 * zoom));
        for (ProjectedBlock block : projected) {
            if (Math.abs(mouseX - block.x) <= radius && Math.abs(mouseY - block.y) <= radius) {
                return block.block.pos;
            }
        }
        return null;
    }

    private List<ProjectedBlock> projectedBlocks() {
        List<ProjectedBlock> projected = new ArrayList<>();
        int centerX = modelX + modelW / 2;
        int centerY = modelY + modelH / 2 + selection.bounds.sizeY() * 4;
        float tile = 16F * zoom;
        for (SavedBlock block : SelectionAlgorithms.sortedForIsometric(selection.blocks.values())) {
            BlockPos pos = block.blockPos();
            float x = pos.getX() - selection.bounds.minX() - selection.bounds.sizeX() / 2.0F;
            float z = pos.getZ() - selection.bounds.minZ() - selection.bounds.sizeZ() / 2.0F;
            float y = pos.getY() - selection.bounds.minY();
            float cos = (float) Math.cos(rotation);
            float sin = (float) Math.sin(rotation);
            float rx = x * cos - z * sin;
            float rz = x * sin + z * cos;
            int sx = Math.round(centerX + (rx - rz) * tile);
            int sy = Math.round(centerY + (rx + rz) * tile * 0.5F - y * tile);
            projected.add(new ProjectedBlock(block, sx, sy));
        }
        return projected;
    }

    private void saveActiveAnnotation() {
        if (activeBlock == null) {
            return;
        }
        JsonObject json = baseAction();
        json.add("annotation", activeAnnotation().toJson());
        PacketDistributor.sendToServer(new DiagramActionPayload("update_block", DiagramDataCodec.GSON.toJson(json)));
    }

    private BlockAnnotation activeAnnotation() {
        return selection.annotationFor(activeBlock);
    }

    private JsonObject baseAction() {
        JsonObject json = new JsonObject();
        json.addProperty("portable", portable);
        json.addProperty("sourceId", sourceId);
        json.addProperty("selectedSlot", selectedSlot);
        return json;
    }

    private void sendSimpleAction(String action) {
        PacketDistributor.sendToServer(new DiagramActionPayload(action, DiagramDataCodec.GSON.toJson(baseAction())));
    }

    private boolean handleRenameMainKey(int keyCode) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            selection.name = renamingMain == null || renamingMain.isBlank() ? selection.name : renamingMain;
            JsonObject json = baseAction();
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
            JsonObject json = baseAction();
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
        if (id == null) {
            return null;
        }
        for (SubSelection subSelection : selection.subSelections) {
            if (subSelection.id == id) {
                return subSelection;
            }
        }
        return null;
    }

    private int colorValue(String name) {
        ChatFormatting formatting = ChatFormatting.getByName(name);
        Integer color = formatting == null ? null : formatting.getColor();
        return color == null ? 0xFF202020 : 0xFF000000 | color;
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

    private String previewInventory(List<InventoryEntry> inventory) {
        int limit = NSMConfig.CONTENT_PREVIEW_ITEMS.get();
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < inventory.size() && i < limit; i++) {
            InventoryEntry entry = inventory.get(i);
            parts.add(entry.itemId() + " x" + entry.count());
        }
        if (inventory.size() > limit) {
            parts.add("…");
        }
        return String.join(", ", parts);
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

    private record ProjectedBlock(SavedBlock block, int x, int y) {
    }
}
