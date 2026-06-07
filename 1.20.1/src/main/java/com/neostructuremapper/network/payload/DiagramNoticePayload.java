package com.neostructuremapper.network.payload;

import net.minecraft.network.FriendlyByteBuf;

public record DiagramNoticePayload(String key, String argument, boolean error) {
    public static void encode(DiagramNoticePayload payload, FriendlyByteBuf buffer) {
        buffer.writeUtf(payload.key, 256);
        buffer.writeUtf(payload.argument, 2_048);
        buffer.writeBoolean(payload.error);
    }

    public static DiagramNoticePayload decode(FriendlyByteBuf buffer) {
        return new DiagramNoticePayload(buffer.readUtf(256), buffer.readUtf(2_048), buffer.readBoolean());
    }

    public static DiagramNoticePayload noArgument(String key, boolean error) {
        return new DiagramNoticePayload(key, "", error);
    }

}
