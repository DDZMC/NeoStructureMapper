package com.neostructuremapper.network;

import com.neostructuremapper.network.payload.DiagramActionPayload;
import com.neostructuremapper.network.payload.DiagramNoticePayload;
import com.neostructuremapper.network.payload.ExportEssPayload;
import com.neostructuremapper.network.payload.OpenDiagramPayload;
import com.neostructuremapper.network.payload.OpenImportPayload;
import com.neostructuremapper.network.payload.SyncSelectionsPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetworking {
    private ModNetworking() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("3");
        registrar.playToClient(SyncSelectionsPayload.TYPE, SyncSelectionsPayload.STREAM_CODEC, ClientPayloadBridge::handleSync);
        registrar.playToClient(OpenDiagramPayload.TYPE, OpenDiagramPayload.STREAM_CODEC, ClientPayloadBridge::handleOpenDiagram);
        registrar.playToClient(OpenImportPayload.TYPE, OpenImportPayload.STREAM_CODEC, ClientPayloadBridge::handleOpenImport);
        registrar.playToServer(DiagramActionPayload.TYPE, DiagramActionPayload.STREAM_CODEC, ServerPayloadHandler::handleAction);
        registrar.playToClient(DiagramNoticePayload.TYPE, DiagramNoticePayload.STREAM_CODEC, ClientPayloadBridge::handleDiagramNotice);
        registrar.playToClient(ExportEssPayload.TYPE, ExportEssPayload.STREAM_CODEC, ClientPayloadBridge::handleExportEss);
    }
}
