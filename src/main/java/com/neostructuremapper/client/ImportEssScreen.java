package com.neostructuremapper.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.network.payload.DiagramActionPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ImportEssScreen extends Screen {
    private final String directory;
    private final List<String> files = new ArrayList<>();
    private int scroll;

    public ImportEssScreen(String json) {
        super(Component.translatable("screen.neostructuremapper.import"));
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        directory = root.get("directory").getAsString();
        JsonArray array = root.getAsJsonArray("files");
        for (var element : array) {
            files.add(element.getAsString());
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int panelX = width / 2 - 180;
        int panelY = 36;
        int panelW = 360;
        int panelH = height - 72;
        graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xF8F4E3C6);
        graphics.renderOutline(panelX, panelY, panelW, panelH, 0xFF7B5A2E);
        graphics.drawCenteredString(font, tr("screen.neostructuremapper.import"), width / 2, panelY + 12, 0xFF4C3218);
        graphics.drawString(font, directory, panelX + 12, panelY + 32, 0xFF6B5533, false);
        if (files.isEmpty()) {
            graphics.drawCenteredString(font, tr("screen.neostructuremapper.import.no_files"), width / 2, panelY + 70, 0xFF4C3218);
        } else {
            int y = panelY + 58 - scroll;
            for (String file : files) {
                if (y > panelY + 48 && y < panelY + panelH - 24) {
                    boolean hovered = mouseX >= panelX + 12 && mouseX < panelX + panelW - 12 && mouseY >= y && mouseY < y + 22;
                    graphics.fill(panelX + 12, y, panelX + panelW - 12, y + 22, hovered ? 0xFFFFD37A : 0xFFE7D2A7);
                    graphics.renderOutline(panelX + 12, y, panelW - 24, 22, 0xFF7B5A2E);
                    graphics.drawString(font, file, panelX + 18, y + 7, 0xFF3C2814, false);
                }
                y += 26;
            }
        }
        graphics.drawCenteredString(font, tr("screen.neostructuremapper.import.hint"), width / 2, panelY + panelH - 20, 0xFF6B5533);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void renderTransparentBackground(GuiGraphics graphics) {
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        int panelX = width / 2 - 180;
        int panelY = 36;
        int panelW = 360;
        int panelH = height - 72;
        int y = panelY + 58 - scroll;
        for (String file : files) {
            if (y > panelY + 48 && y < panelY + panelH - 24 && mouseX >= panelX + 12 && mouseX < panelX + panelW - 12 && mouseY >= y && mouseY < y + 22) {
                JsonObject json = new JsonObject();
                json.addProperty("file", file);
                PacketDistributor.sendToServer(new DiagramActionPayload("import_ess", DiagramDataCodec.GSON.toJson(json)));
                onClose();
                return true;
            }
            y += 26;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int maxScroll = Math.max(0, files.size() * 26 - (height - 150));
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(scrollY * 18)));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
