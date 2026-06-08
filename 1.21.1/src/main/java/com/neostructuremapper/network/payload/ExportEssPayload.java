package com.neostructuremapper.network.payload;

import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.data.MainSelection;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ExportEssPayload(String json) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ExportEssPayload> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(NeoStructureMapper.MOD_ID, "export_ess"));
    public static final StreamCodec<ByteBuf, ExportEssPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(PayloadLimits.LARGE_JSON), ExportEssPayload::json,
            ExportEssPayload::new
    );

    public static ExportEssPayload fromSelection(MainSelection selection) {
        return new ExportEssPayload(DiagramDataCodec.toJson(selection));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
