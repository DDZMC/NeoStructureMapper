package com.neostructuremapper.network.payload;

import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.data.MainSelection;
import net.minecraft.network.FriendlyByteBuf;

public record ExportEssPayload(String json) {
    public static void encode(ExportEssPayload payload, FriendlyByteBuf buffer) {
        buffer.writeUtf(payload.json, PayloadLimits.LARGE_JSON);
    }

    public static ExportEssPayload decode(FriendlyByteBuf buffer) {
        return new ExportEssPayload(buffer.readUtf(PayloadLimits.LARGE_JSON));
    }

    public static ExportEssPayload fromSelection(MainSelection selection) {
        return new ExportEssPayload(DiagramDataCodec.toJson(selection));
    }
}
