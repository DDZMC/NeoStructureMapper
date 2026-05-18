package com.neostructuremapper.network.payload;

import com.neostructuremapper.NeoStructureMapper;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record DiagramNoticePayload(String key, String argument, boolean error) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<DiagramNoticePayload> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(NeoStructureMapper.MOD_ID, "diagram_notice"));
    public static final StreamCodec<ByteBuf, DiagramNoticePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(256), DiagramNoticePayload::key,
            ByteBufCodecs.stringUtf8(2_048), DiagramNoticePayload::argument,
            ByteBufCodecs.BOOL, DiagramNoticePayload::error,
            DiagramNoticePayload::new
    );

    public static DiagramNoticePayload noArgument(String key, boolean error) {
        return new DiagramNoticePayload(key, "", error);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
