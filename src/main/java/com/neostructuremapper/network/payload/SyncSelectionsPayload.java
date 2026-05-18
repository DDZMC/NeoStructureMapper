package com.neostructuremapper.network.payload;

import com.neostructuremapper.NeoStructureMapper;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SyncSelectionsPayload(String json) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SyncSelectionsPayload> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(NeoStructureMapper.MOD_ID, "sync_selections"));
    public static final StreamCodec<ByteBuf, SyncSelectionsPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(PayloadLimits.LARGE_JSON), SyncSelectionsPayload::json,
            SyncSelectionsPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
