package com.neostructuremapper.network.payload;

import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.data.MainSelection;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record OpenDiagramPayload(String json, String contextJson, boolean portable, int sourceId, int selectedSlot) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<OpenDiagramPayload> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(NeoStructureMapper.MOD_ID, "open_diagram"));
    public static final StreamCodec<ByteBuf, OpenDiagramPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(PayloadLimits.LARGE_JSON), OpenDiagramPayload::json,
            ByteBufCodecs.stringUtf8(PayloadLimits.LARGE_JSON), OpenDiagramPayload::contextJson,
            ByteBufCodecs.BOOL, OpenDiagramPayload::portable,
            ByteBufCodecs.VAR_INT, OpenDiagramPayload::sourceId,
            ByteBufCodecs.VAR_INT, OpenDiagramPayload::selectedSlot,
            OpenDiagramPayload::new
    );

    public static OpenDiagramPayload world(MainSelection selection, String contextJson) {
        return new OpenDiagramPayload(DiagramDataCodec.toJson(selection), contextJson, false, selection.id, -1);
    }

    public static OpenDiagramPayload portable(MainSelection selection, int selectedSlot) {
        return new OpenDiagramPayload(DiagramDataCodec.toJson(selection), "", true, selection.id, selectedSlot);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
