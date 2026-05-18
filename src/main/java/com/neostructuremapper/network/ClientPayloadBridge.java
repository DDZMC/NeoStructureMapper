package com.neostructuremapper.network;

import com.neostructuremapper.client.ClientHooks;
import com.neostructuremapper.network.payload.DiagramActionPayload;
import com.neostructuremapper.network.payload.DiagramNoticePayload;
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
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientHooks.handleSync(payload);
        }
    }

    public static void handleOpenDiagram(OpenDiagramPayload payload, IPayloadContext context) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientHooks.handleOpenDiagram(payload);
        }
    }

    public static void handleOpenImport(OpenImportPayload payload, IPayloadContext context) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientHooks.handleOpenImport(payload);
        }
    }

    public static void ignoreAction(DiagramActionPayload payload, IPayloadContext context) {
    }

    public static void handleDiagramNotice(DiagramNoticePayload payload, IPayloadContext context) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientHooks.handleDiagramNotice(payload);
        }
    }
}
