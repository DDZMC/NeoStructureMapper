package com.neostructuremapper.client;

import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.data.MainSelection;
import com.neostructuremapper.network.payload.OpenDiagramPayload;
import com.neostructuremapper.network.payload.OpenImportPayload;
import com.neostructuremapper.network.payload.SyncSelectionsPayload;
import net.minecraft.client.Minecraft;

public final class ClientHooks {
    private ClientHooks() {
    }

    public static void handleSync(SyncSelectionsPayload payload) {
        Minecraft.getInstance().execute(() -> ClientSelectionCache.update(payload.json()));
    }

    public static void handleOpenDiagram(OpenDiagramPayload payload) {
        Minecraft.getInstance().execute(() -> {
            MainSelection selection = DiagramDataCodec.selectionFromJson(payload.json());
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.screen instanceof DiagramScreen screen && screen.isSameSource(payload.portable(), payload.sourceId(), payload.selectedSlot())) {
                screen.refreshData(selection, payload.contextJson());
            } else {
                minecraft.setScreen(new DiagramScreen(selection, payload.contextJson(), payload.portable(), payload.sourceId(), payload.selectedSlot()));
            }
        });
    }

    public static void handleOpenImport(OpenImportPayload payload) {
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new ImportEssScreen(payload.json())));
    }
}
