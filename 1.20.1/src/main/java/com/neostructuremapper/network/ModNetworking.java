package com.neostructuremapper.network;

import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.network.payload.DiagramActionPayload;
import com.neostructuremapper.network.payload.DiagramNoticePayload;
import com.neostructuremapper.network.payload.ExportEssPayload;
import com.neostructuremapper.network.payload.OpenDiagramPayload;
import com.neostructuremapper.network.payload.OpenImportPayload;
import com.neostructuremapper.network.payload.SyncSelectionsPayload;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ModNetworking {
    private static final String PROTOCOL_VERSION = "3";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(NeoStructureMapper.MOD_ID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );
    private static boolean registered;

    private ModNetworking() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        int id = 0;
        CHANNEL.registerMessage(id++, SyncSelectionsPayload.class, SyncSelectionsPayload::encode, SyncSelectionsPayload::decode, ClientPayloadBridge::handleSync, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, OpenDiagramPayload.class, OpenDiagramPayload::encode, OpenDiagramPayload::decode, ClientPayloadBridge::handleOpenDiagram, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, OpenImportPayload.class, OpenImportPayload::encode, OpenImportPayload::decode, ClientPayloadBridge::handleOpenImport, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, DiagramActionPayload.class, DiagramActionPayload::encode, DiagramActionPayload::decode, ServerPayloadHandler::handleAction, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, DiagramNoticePayload.class, DiagramNoticePayload::encode, DiagramNoticePayload::decode, ClientPayloadBridge::handleDiagramNotice, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, ExportEssPayload.class, ExportEssPayload::encode, ExportEssPayload::decode, ClientPayloadBridge::handleExportEss, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void sendToPlayer(ServerPlayer player, Object payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), payload);
    }

    public static void sendToServer(Object payload) {
        CHANNEL.sendToServer(payload);
    }
}
