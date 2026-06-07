package com.neostructuremapper.network.payload;

import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.data.MainSelection;
import net.minecraft.network.FriendlyByteBuf;

public record OpenDiagramPayload(String json, String contextJson, boolean portable, int sourceId, int selectedSlot) {
    public static void encode(OpenDiagramPayload payload, FriendlyByteBuf buffer) {
        buffer.writeUtf(payload.json, PayloadLimits.LARGE_JSON);
        buffer.writeUtf(payload.contextJson, PayloadLimits.LARGE_JSON);
        buffer.writeBoolean(payload.portable);
        buffer.writeVarInt(payload.sourceId);
        buffer.writeVarInt(payload.selectedSlot);
    }

    public static OpenDiagramPayload decode(FriendlyByteBuf buffer) {
        return new OpenDiagramPayload(
                buffer.readUtf(PayloadLimits.LARGE_JSON),
                buffer.readUtf(PayloadLimits.LARGE_JSON),
                buffer.readBoolean(),
                buffer.readVarInt(),
                buffer.readVarInt()
        );
    }

    public static OpenDiagramPayload world(MainSelection selection, String contextJson) {
        return new OpenDiagramPayload(DiagramDataCodec.toJson(selection), contextJson, false, selection.id, -1);
    }

    public static OpenDiagramPayload portable(MainSelection selection, int selectedSlot) {
        return new OpenDiagramPayload(DiagramDataCodec.toJson(selection), "", true, selection.id, selectedSlot);
    }

}
