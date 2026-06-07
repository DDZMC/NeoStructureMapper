package com.neostructuremapper.network.payload;

import net.minecraft.network.FriendlyByteBuf;

public record SyncSelectionsPayload(String json) {
    public static void encode(SyncSelectionsPayload payload, FriendlyByteBuf buffer) {
        buffer.writeUtf(payload.json, PayloadLimits.LARGE_JSON);
    }

    public static SyncSelectionsPayload decode(FriendlyByteBuf buffer) {
        return new SyncSelectionsPayload(buffer.readUtf(PayloadLimits.LARGE_JSON));
    }
}
