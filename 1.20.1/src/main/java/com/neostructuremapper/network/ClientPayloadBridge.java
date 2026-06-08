package com.neostructuremapper.network;

import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.network.payload.DiagramNoticePayload;
import com.neostructuremapper.network.payload.ExportEssPayload;
import com.neostructuremapper.network.payload.OpenDiagramPayload;
import com.neostructuremapper.network.payload.OpenImportPayload;
import com.neostructuremapper.network.payload.SyncSelectionsPayload;
import java.util.function.Supplier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.NetworkEvent;

public final class ClientPayloadBridge {
    private ClientPayloadBridge() {
    }

    public static void handleSync(SyncSelectionsPayload payload, Supplier<NetworkEvent.Context> contextSupplier) {
        handleClientPayload("handleSync", SyncSelectionsPayload.class, payload, contextSupplier);
    }

    public static void handleOpenDiagram(OpenDiagramPayload payload, Supplier<NetworkEvent.Context> contextSupplier) {
        handleClientPayload("handleOpenDiagram", OpenDiagramPayload.class, payload, contextSupplier);
    }

    public static void handleOpenImport(OpenImportPayload payload, Supplier<NetworkEvent.Context> contextSupplier) {
        handleClientPayload("handleOpenImport", OpenImportPayload.class, payload, contextSupplier);
    }

    public static void handleDiagramNotice(DiagramNoticePayload payload, Supplier<NetworkEvent.Context> contextSupplier) {
        handleClientPayload("handleDiagramNotice", DiagramNoticePayload.class, payload, contextSupplier);
    }

    public static void handleExportEss(ExportEssPayload payload, Supplier<NetworkEvent.Context> contextSupplier) {
        handleClientPayload("handleExportEss", ExportEssPayload.class, payload, contextSupplier);
    }

    private static <T> void handleClientPayload(String method, Class<T> payloadType, T payload, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist != Dist.CLIENT) {
                return;
            }
            try {
                Class<?> hooks = Class.forName("com.neostructuremapper.client.ClientHooks");
                hooks.getMethod(method, payloadType).invoke(null, payload);
            } catch (ReflectiveOperationException ex) {
                NeoStructureMapper.LOGGER.error("Failed to dispatch client payload {}", method, ex);
            }
        });
        context.setPacketHandled(true);
    }
}
