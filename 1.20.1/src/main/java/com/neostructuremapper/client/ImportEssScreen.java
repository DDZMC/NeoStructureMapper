package com.neostructuremapper.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.data.MainSelection;
import com.neostructuremapper.data.SelectionStorage;
import com.neostructuremapper.export.EssExporter;
import com.neostructuremapper.network.ModNetworking;
import com.neostructuremapper.network.payload.DiagramActionPayload;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ImportEssScreen extends Screen {
    private final String directoryLabel;
    private final List<EssEntry> files = new ArrayList<>();
    private int scroll;

    public ImportEssScreen(String json) {
        super(Component.translatable("screen.neostructuremapper.import"));
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        String localDirectory = SelectionStorage.exportDirectory().getFileName().toString();
        String serverDirectory = root.has("serverDirectory") ? root.get("serverDirectory").getAsString() : root.get("directory").getAsString();
        boolean serverEnabled = !root.has("serverEnabled") || root.get("serverEnabled").getAsBoolean();
        directoryLabel = tr("screen.neostructuremapper.import.directories", localDirectory, serverEnabled ? serverDirectory : tr("screen.neostructuremapper.import.server_disabled"));
        loadLocalFiles();
        JsonArray array = root.has("serverFiles") ? root.getAsJsonArray("serverFiles") : root.getAsJsonArray("files");
        if (serverEnabled && array != null) {
            for (var element : array) {
                files.add(new EssEntry(Source.SERVER, element.getAsString()));
            }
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
        graphics.drawString(font, directoryLabel, panelX + 12, panelY + 32, 0xFF6B5533, false);
        if (files.isEmpty()) {
            graphics.drawCenteredString(font, tr("screen.neostructuremapper.import.no_files"), width / 2, panelY + 70, 0xFF4C3218);
        } else {
            int y = panelY + 58 - scroll;
            for (EssEntry entry : files) {
                if (isVisibleRow(y, panelY, panelH)) {
                    boolean hovered = mouseX >= panelX + 12 && mouseX < panelX + panelW - 12 && mouseY >= y && mouseY < y + 22;
                    graphics.fill(panelX + 12, y, panelX + panelW - 12, y + 22, hovered ? 0xFFFFD37A : 0xFFE7D2A7);
                    graphics.renderOutline(panelX + 12, y, panelW - 24, 22, 0xFF7B5A2E);
                    graphics.drawString(font, entry.displayName(), panelX + 18, y + 7, 0xFF3C2814, false);
                }
                y += 26;
            }
        }
        int buttonY = buttonY(panelY, panelH);
        drawButton(graphics, refreshButtonX(panelX), buttonY, tr("screen.neostructuremapper.import.refresh"));
        drawButton(graphics, openButtonX(panelX), buttonY, tr("screen.neostructuremapper.import.open_directory"));
        graphics.drawCenteredString(font, tr("screen.neostructuremapper.import.hint"), width / 2, panelY + panelH - 20, 0xFF6B5533);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawButton(GuiGraphics graphics, int x, int y, String label) {
        graphics.fill(x, y, x + 94, y + 20, 0xFFE7D2A7);
        graphics.renderOutline(x, y, 94, 20, 0xFF7B5A2E);
        graphics.drawCenteredString(font, label, x + 47, y + 6, 0xFF3C2814);
    }

    private static boolean isVisibleRow(int y, int panelY, int panelH) {
        return y >= panelY + 58 && y + 22 <= listBottom(panelY, panelH);
    }

    private static int listBottom(int panelY, int panelH) {
        return panelY + panelH - 56;
    }

    private static int buttonY(int panelY, int panelH) {
        return panelY + panelH - 48;
    }

    private static int refreshButtonX(int panelX) {
        return panelX + 12;
    }

    private static int openButtonX(int panelX) {
        return panelX + 112;
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    @Override
    public void renderBackground(GuiGraphics graphics) {
    }

    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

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
        int buttonY = buttonY(panelY, panelH);
        if (inRect(mouseX, mouseY, refreshButtonX(panelX), buttonY, 94, 20)) {
            ModNetworking.sendToServer(new DiagramActionPayload("refresh_import", "{}"));
            return true;
        }
        if (inRect(mouseX, mouseY, openButtonX(panelX), buttonY, 94, 20)) {
            openDirectory();
            return true;
        }
        int y = panelY + 58 - scroll;
        for (EssEntry entry : files) {
            if (isVisibleRow(y, panelY, panelH) && mouseX >= panelX + 12 && mouseX < panelX + panelW - 12 && mouseY >= y && mouseY < y + 22) {
                importEntry(entry);
                return true;
            }
            y += 26;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void importEntry(EssEntry entry) {
        JsonObject json = new JsonObject();
        json.addProperty("source", entry.source().id);
        json.addProperty("file", entry.file);
        if (entry.source() == Source.CLIENT) {
            try {
                MainSelection selection = EssExporter.importSelection(entry.file);
                json.addProperty("selection", DiagramDataCodec.toJson(selection));
            } catch (IOException | RuntimeException ex) {
                showImportError(ex);
                return;
            }
        }
        ModNetworking.sendToServer(new DiagramActionPayload("import_ess", DiagramDataCodec.GSON.toJson(json)));
        onClose();
    }

    private void loadLocalFiles() {
        Path directory = SelectionStorage.exportDirectory();
        try {
            Files.createDirectories(directory);
            try (var stream = Files.list(directory)) {
                stream.filter(path -> path.getFileName().toString().endsWith(".ess"))
                        .sorted()
                        .forEach(path -> files.add(new EssEntry(Source.CLIENT, path.getFileName().toString())));
            }
        } catch (IOException ignored) {
        }
    }

    private void showImportError(Exception ex) {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.displayClientMessage(Component.translatable("message.neostructuremapper.import_ess_failed", String.valueOf(ex.getMessage())), true);
        }
    }

    private void openDirectory() {
        try {
            Path directory = SelectionStorage.exportDirectory().toAbsolutePath().normalize();
            Files.createDirectories(directory);
            Util.getPlatform().openUri(directory.toUri());
        } catch (IOException | RuntimeException ignored) {
        }
    }

    private static boolean inRect(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        int panelY = 36;
        int panelH = height - 72;
        int viewportHeight = Math.max(1, listBottom(panelY, panelH) - (panelY + 58));
        int maxScroll = Math.max(0, files.size() * 26 - viewportHeight);
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(scrollY * 18)));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private record EssEntry(Source source, String file) {
        private String displayName() {
            return tr(source.translationKey, file);
        }
    }

    private enum Source {
        CLIENT("client", "screen.neostructuremapper.import.source.client"),
        SERVER("server", "screen.neostructuremapper.import.source.server");

        private final String id;
        private final String translationKey;

        Source(String id, String translationKey) {
            this.id = id;
            this.translationKey = translationKey;
        }
    }
}
