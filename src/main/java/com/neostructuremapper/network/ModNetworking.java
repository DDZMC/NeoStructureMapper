package com.neostructuremapper.network;

import com.neostructuremapper.network.payload.DiagramActionPayload;
import com.neostructuremapper.network.payload.DiagramNoticePayload;
import com.neostructuremapper.network.payload.OpenDiagramPayload;
import com.neostructuremapper.network.payload.OpenImportPayload;
import com.neostructuremapper.network.payload.SyncSelectionsPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetworking {
    private ModNetworking() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playBidirectional(SyncSelectionsPayload.TYPE, SyncSelectionsPayload.STREAM_CODEC,
                new DirectionalPayloadHandler<>(ClientPayloadBridge::handleSync, ServerPayloadHandler::ignoreSync));
        registrar.playBidirectional(OpenDiagramPayload.TYPE, OpenDiagramPayload.STREAM_CODEC,
                new DirectionalPayloadHandler<>(ClientPayloadBridge::handleOpenDiagram, ServerPayloadHandler::ignoreOpenDiagram));
        registrar.playBidirectional(OpenImportPayload.TYPE, OpenImportPayload.STREAM_CODEC,
                new DirectionalPayloadHandler<>(ClientPayloadBridge::handleOpenImport, ServerPayloadHandler::ignoreOpenImport));
        registrar.playBidirectional(DiagramActionPayload.TYPE, DiagramActionPayload.STREAM_CODEC,
                new DirectionalPayloadHandler<>(ClientPayloadBridge::ignoreAction, ServerPayloadHandler::handleAction));
        registrar.playBidirectional(DiagramNoticePayload.TYPE, DiagramNoticePayload.STREAM_CODEC,
                new DirectionalPayloadHandler<>(ClientPayloadBridge::handleDiagramNotice, ServerPayloadHandler::ignoreDiagramNotice));
    }
}
