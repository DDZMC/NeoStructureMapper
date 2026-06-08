package com.neostructuremapper.network;

import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.network.payload.DiagramNoticePayload;
import com.neostructuremapper.network.payload.ExportEssPayload;
import com.neostructuremapper.network.payload.OpenDiagramPayload;
import com.neostructuremapper.network.payload.OpenImportPayload;
import com.neostructuremapper.network.payload.SyncSelectionsPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class ClientPayloadBridge {
    private ClientPayloadBridge() {
    }

    public static void handleSync(SyncSelectionsPayload payload, IPayloadContext context) {
        handleClientPayload("handleSync", SyncSelectionsPayload.class, payload);
    }

    public static void handleOpenDiagram(OpenDiagramPayload payload, IPayloadContext context) {
        handleClientPayload("handleOpenDiagram", OpenDiagramPayload.class, payload);
    }

    public static void handleOpenImport(OpenImportPayload payload, IPayloadContext context) {
        handleClientPayload("handleOpenImport", OpenImportPayload.class, payload);
    }

    public static void handleDiagramNotice(DiagramNoticePayload payload, IPayloadContext context) {
        handleClientPayload("handleDiagramNotice", DiagramNoticePayload.class, payload);
    }

    public static void handleExportEss(ExportEssPayload payload, IPayloadContext context) {
        handleClientPayload("handleExportEss", ExportEssPayload.class, payload);
    }

    private static <T> void handleClientPayload(String method, Class<T> payloadType, T payload) {
        if (FMLEnvironment.dist != Dist.CLIENT) {
            return;
        }
        try {
            Class<?> hooks = Class.forName("com.neostructuremapper.client.ClientHooks");
            hooks.getMethod(method, payloadType).invoke(null, payload);
        } catch (ReflectiveOperationException ex) {
            NeoStructureMapper.LOGGER.error("Failed to dispatch client payload {}", method, ex);
        }
    }
}
