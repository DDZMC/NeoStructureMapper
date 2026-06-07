package com.neostructuremapper.client;

import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.data.MainSelection;
import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.network.payload.DiagramNoticePayload;
import com.neostructuremapper.network.payload.OpenDiagramPayload;
import com.neostructuremapper.network.payload.OpenImportPayload;
import com.neostructuremapper.network.payload.SyncSelectionsPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class ClientHooks {
    private ClientHooks() {
    }

    public static void handleSync(SyncSelectionsPayload payload) {
        Minecraft.getInstance().execute(() -> ClientSelectionCache.update(payload.json()));
    }

    public static void handleOpenDiagram(OpenDiagramPayload payload) {
        Minecraft.getInstance().execute(() -> {
            try {
                MainSelection selection = DiagramDataCodec.selectionFromJson(payload.json());
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft.screen instanceof DiagramScreen screen && screen.isSameSource(payload.portable(), payload.sourceId(), payload.selectedSlot())) {
                    screen.refreshData(selection, payload.contextJson());
                } else {
                    minecraft.setScreen(new DiagramScreen(selection, payload.contextJson(), payload.portable(), payload.sourceId(), payload.selectedSlot()));
                }
            } catch (RuntimeException ex) {
                NeoStructureMapper.LOGGER.error("Failed to open diagram payload", ex);
            }
        });
    }

    public static void handleOpenImport(OpenImportPayload payload) {
        Minecraft.getInstance().execute(() -> {
            try {
                Minecraft.getInstance().setScreen(new ImportEssScreen(payload.json()));
            } catch (RuntimeException ex) {
                NeoStructureMapper.LOGGER.error("Failed to open ESS import payload", ex);
            }
        });
    }

    public static void handleDiagramNotice(DiagramNoticePayload payload) {
        Minecraft.getInstance().execute(() -> {
            Component message = payload.argument().isEmpty()
                    ? Component.translatable(payload.key())
                    : Component.translatable(payload.key(), payload.argument());
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.screen instanceof DiagramScreen screen) {
                screen.showNotice(message, payload.error());
                if (shouldOpenExportFolder(payload)) {
                    screen.openExportFolder(payload.argument());
                }
            } else if (minecraft.player != null) {
                minecraft.player.displayClientMessage(message, true);
            }
        });
    }

    private static boolean shouldOpenExportFolder(DiagramNoticePayload payload) {
        return !payload.error()
                && !payload.argument().isBlank()
                && "message.neostructuremapper.export_ess".equals(payload.key());
    }
}
