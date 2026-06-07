package com.neostructuremapper.network.payload;

import net.minecraft.network.FriendlyByteBuf;

public record DiagramActionPayload(String action, String json) {
    public static void encode(DiagramActionPayload payload, FriendlyByteBuf buffer) {
        buffer.writeUtf(payload.action, 64);
        buffer.writeUtf(payload.json, PayloadLimits.ACTION_JSON);
    }

    public static DiagramActionPayload decode(FriendlyByteBuf buffer) {
        return new DiagramActionPayload(buffer.readUtf(64), buffer.readUtf(PayloadLimits.ACTION_JSON));
    }
}
