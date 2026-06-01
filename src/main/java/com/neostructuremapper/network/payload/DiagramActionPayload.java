package com.neostructuremapper.network.payload;

import com.neostructuremapper.NeoStructureMapper;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record DiagramActionPayload(String action, String json) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<DiagramActionPayload> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(NeoStructureMapper.MOD_ID, "diagram_action"));
    public static final StreamCodec<ByteBuf, DiagramActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64), DiagramActionPayload::action,
            ByteBufCodecs.stringUtf8(PayloadLimits.ACTION_JSON), DiagramActionPayload::json,
            DiagramActionPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
