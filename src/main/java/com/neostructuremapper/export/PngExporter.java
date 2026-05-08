package com.neostructuremapper.export;

import com.neostructuremapper.NSMConfig;
import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.data.BlockAnnotation;
import com.neostructuremapper.data.GraffitiStroke;
import com.neostructuremapper.data.InventoryEntry;
import com.neostructuremapper.data.MainSelection;
import com.neostructuremapper.data.PositionKey;
import com.neostructuremapper.data.SavedBlock;
import com.neostructuremapper.data.SelectionAlgorithms;
import com.neostructuremapper.data.SelectionStorage;
import com.neostructuremapper.data.SubSelection;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

public final class PngExporter {
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    private PngExporter() {
    }

    public static Path export(MainSelection selection, ServerPlayer player) throws IOException {
        Path directory = SelectionStorage.exportDirectory();
        Files.createDirectories(directory);
        Path path = directory.resolve(EssExporter.baseName(selection) + "-" + LocalDateTime.now().format(FILE_TIME) + ".png");
        BufferedImage image = render(selection, player);
        ImageIO.write(image, "PNG", path.toFile());
        return path;
    }

    private static BufferedImage render(MainSelection selection, ServerPlayer player) {
        List<SavedBlock> blocks = SelectionAlgorithms.sortedForIsometric(selection.blocks.values());
        Map<String, Integer> depths = SelectionAlgorithms.shellDepths(blocks);
        int maxDepth = SelectionAlgorithms.maxDepth(depths);
        List<AnnotationBox> annotations = annotationBoxes(selection);
        int tile = 22;
        int modelWidth = Math.max(520, (selection.bounds.sizeX() + selection.bounds.sizeZ()) * tile + 220);
        int modelHeight = Math.max(360, (selection.bounds.sizeX() + selection.bounds.sizeZ()) * tile / 2 + selection.bounds.sizeY() * tile + 180);
        int calloutWidth = annotations.isEmpty() ? 0 : 360;
        int width = modelWidth + calloutWidth + 160;
        int height = Math.max(modelHeight + 180, 180 + annotations.size() * 92);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setColor(new Color(236, 222, 190));
        graphics.fillRect(0, 0, width, height);
        graphics.setColor(new Color(208, 188, 144));
        for (int x = 0; x < width; x += 24) {
            graphics.drawLine(x, 0, x, height);
        }
        for (int y = 0; y < height; y += 24) {
            graphics.drawLine(0, y, width, y);
        }
        int centerX = modelWidth / 2;
        int baseY = 110 + (selection.bounds.sizeX() + selection.bounds.sizeZ()) * tile / 4 + selection.bounds.sizeY() * tile;
        NSMConfig.PngMode mode = NSMConfig.PNG_MODE.get();
        for (SavedBlock block : blocks) {
            int depth = depths.getOrDefault(block.pos, 0);
            boolean noted = selection.annotations.containsKey(block.pos) && selection.annotations.get(block.pos).hasVisibleContent();
            float alpha = alphaFor(mode, depth, maxDepth, noted);
            if (alpha <= 0.01F) {
                continue;
            }
            drawCube(graphics, block, selection, centerX, baseY, tile, alpha);
        }
        drawExportInfo(graphics, selection, player);
        drawCallouts(graphics, selection, annotations, centerX, baseY, tile, modelWidth + 48);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
        graphics.setColor(new Color(90, 70, 42, 160));
        graphics.drawString(NeoStructureMapper.MOD_NAME, width - 240, height - 34);
        graphics.dispose();
        return image;
    }

    private static float alphaFor(NSMConfig.PngMode mode, int depth, int maxDepth, boolean noted) {
        float transparent = NSMConfig.ONION_TRANSPARENCY.get().floatValue();
        return switch (mode) {
            case SOLID -> 1.0F;
            case NOTED -> noted ? 1.0F : transparent;
            case ONION -> depth == maxDepth ? 1.0F : transparent;
        };
    }

    private static void drawCube(Graphics2D graphics, SavedBlock block, MainSelection selection, int centerX, int baseY, int tile, float alpha) {
        BlockPos pos = block.blockPos();
        int x = pos.getX() - selection.bounds.minX();
        int y = pos.getY() - selection.bounds.minY();
        int z = pos.getZ() - selection.bounds.minZ();
        int sx = centerX + (x - z) * tile;
        int sy = baseY + (x + z) * tile / 2 - y * tile;
        Color base = new Color(block.color, true);
        Color top = withAlpha(base.brighter(), alpha);
        Color left = withAlpha(base.darker(), alpha);
        Color right = withAlpha(base, alpha);
        Polygon topPoly = new Polygon(new int[]{sx, sx + tile, sx, sx - tile}, new int[]{sy - tile, sy - tile / 2, sy, sy - tile / 2}, 4);
        Polygon leftPoly = new Polygon(new int[]{sx - tile, sx, sx, sx - tile}, new int[]{sy - tile / 2, sy, sy + tile, sy + tile / 2}, 4);
        Polygon rightPoly = new Polygon(new int[]{sx, sx + tile, sx + tile, sx}, new int[]{sy, sy - tile / 2, sy + tile / 2, sy + tile}, 4);
        graphics.setColor(left);
        graphics.fill(leftPoly);
        graphics.setColor(right);
        graphics.fill(rightPoly);
        graphics.setColor(top);
        graphics.fill(topPoly);
        graphics.setColor(new Color(50, 42, 30, Math.round(alpha * 150)));
        graphics.drawPolygon(leftPoly);
        graphics.drawPolygon(rightPoly);
        graphics.drawPolygon(topPoly);
    }

    private static Color withAlpha(Color color, float alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.max(18, Math.min(255, Math.round(alpha * 255))));
    }

    private static List<AnnotationBox> annotationBoxes(MainSelection selection) {
        List<AnnotationBox> result = new ArrayList<>();
        for (Map.Entry<String, BlockAnnotation> entry : selection.annotations.entrySet()) {
            SavedBlock block = selection.blocks.get(entry.getKey());
            if (block != null && (entry.getValue().hasVisibleContent() || !block.inventory.isEmpty())) {
                result.add(new AnnotationBox(entry.getKey(), entry.getValue(), block.inventory));
            }
        }
        for (SavedBlock block : selection.blocks.values()) {
            if (!block.inventory.isEmpty() && !selection.annotations.containsKey(block.pos)) {
                result.add(new AnnotationBox(block.pos, new BlockAnnotation(block.pos), block.inventory));
            }
        }
        return result;
    }

    private static void drawExportInfo(Graphics2D graphics, MainSelection selection, ServerPlayer player) {
        int x = 28;
        int y = 24;
        int height = 76 + selection.subSelections.size() * 18;
        graphics.setColor(new Color(246, 232, 196, 230));
        graphics.fillRoundRect(x, y, 430, height, 18, 18);
        graphics.setColor(new Color(104, 76, 40));
        graphics.drawRoundRect(x, y, 430, height, 18, 18);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        graphics.drawString(selection.displayName() + " (#" + selection.id + ")", x + 16, y + 24);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        int lineY = y + 44;
        for (SubSelection sub : selection.subSelections) {
            graphics.setColor(new Color(sub.colorArgb, true));
            graphics.drawString(sub.name + " (#" + sub.id + ")", x + 16, lineY);
            lineY += 18;
        }
        graphics.setColor(new Color(104, 76, 40));
        graphics.drawString("导出时间：" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")), x + 16, lineY);
        lineY += 18;
        Color avatar = new Color(0xFF000000 | (player.getUUID().hashCode() & 0x00FFFFFF), true);
        graphics.setColor(avatar);
        graphics.fillRoundRect(x + 16, lineY - 12, 14, 14, 5, 5);
        graphics.setColor(new Color(104, 76, 40));
        graphics.drawString(player.getGameProfile().getName(), x + 36, lineY);
    }

    private static void drawCallouts(Graphics2D graphics, MainSelection selection, List<AnnotationBox> boxes, int centerX, int baseY, int tile, int boxX) {
        int y = 132;
        graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        for (AnnotationBox box : boxes) {
            int boxHeight = Math.max(76, 38 + SelectionAlgorithms.wrappedLines(box.annotation.note, 34).size() * 16 + (box.inventory.isEmpty() ? 0 : 20));
            BlockPos pos = PositionKey.parse(box.posKey);
            int relX = pos.getX() - selection.bounds.minX();
            int relY = pos.getY() - selection.bounds.minY();
            int relZ = pos.getZ() - selection.bounds.minZ();
            int sx = centerX + (relX - relZ) * tile;
            int sy = baseY + (relX + relZ) * tile / 2 - relY * tile - tile / 2;
            graphics.setColor(new Color(104, 76, 40));
            graphics.setStroke(new BasicStroke(2F));
            graphics.drawLine(sx, sy, boxX, y + 18);
            graphics.drawLine(boxX, y + 18, boxX + 18, y + 18);
            graphics.setColor(new Color(248, 237, 207, 235));
            graphics.fillRoundRect(boxX + 18, y, 310, boxHeight, 14, 14);
            graphics.setColor(new Color(104, 76, 40));
            graphics.drawRoundRect(boxX + 18, y, 310, boxHeight, 14, 14);
            int textY = y + 20;
            if (!box.inventory.isEmpty()) {
                graphics.drawString(inventoryLine(box.inventory), boxX + 32, textY);
                textY += 8;
                graphics.drawLine(boxX + 30, textY, boxX + 314, textY);
                textY += 18;
            }
            graphics.setColor(new Color(44, 35, 26));
            for (String line : SelectionAlgorithms.wrappedLines(box.annotation.note, 34)) {
                graphics.drawString(line, boxX + 32, textY);
                textY += 16;
            }
            drawMiniGraffiti(graphics, box.annotation, boxX + 36, textY, 120, 36);
            y += boxHeight + 18;
        }
    }

    private static String inventoryLine(List<InventoryEntry> inventory) {
        int limit = NSMConfig.PNG_CONTENT_ITEMS.get();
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

    private static void drawMiniGraffiti(Graphics2D graphics, BlockAnnotation annotation, int x, int y, int width, int height) {
        if (annotation.graffiti.isEmpty()) {
            return;
        }
        graphics.setColor(new Color(255, 255, 255, 160));
        graphics.fillRoundRect(x, y, width, height, 8, 8);
        for (GraffitiStroke stroke : annotation.graffiti) {
            graphics.setColor(new Color(stroke.color, true));
            graphics.setStroke(new BasicStroke(Math.max(1F, stroke.size / 2F), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int i = 1; i < stroke.points.size(); i++) {
                GraffitiStroke.Point a = stroke.points.get(i - 1);
                GraffitiStroke.Point b = stroke.points.get(i);
                graphics.drawLine(x + Math.round(a.x() * width), y + Math.round(a.y() * height), x + Math.round(b.x() * width), y + Math.round(b.y() * height));
            }
        }
    }

    private record AnnotationBox(String posKey, BlockAnnotation annotation, List<InventoryEntry> inventory) {
    }
}
