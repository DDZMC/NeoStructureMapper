package com.neostructuremapper.network.payload;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.data.SelectionStorage;
import io.netty.buffer.ByteBuf;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record OpenImportPayload(String json) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<OpenImportPayload> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(NeoStructureMapper.MOD_ID, "open_import"));
    public static final StreamCodec<ByteBuf, OpenImportPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(PayloadLimits.ACTION_JSON), OpenImportPayload::json,
            OpenImportPayload::new
    );

    public static OpenImportPayload fromFiles(boolean includeServerFiles) {
        JsonObject root = new JsonObject();
        Path directory = SelectionStorage.exportDirectory();
        root.addProperty("serverDirectory", directory.getFileName().toString());
        root.addProperty("serverEnabled", includeServerFiles);
        JsonArray files = new JsonArray();
        if (includeServerFiles) {
            try {
                Files.createDirectories(directory);
                try (var stream = Files.list(directory)) {
                    stream.filter(path -> path.getFileName().toString().endsWith(".ess"))
                            .sorted()
                            .forEach(path -> files.add(path.getFileName().toString()));
                }
            } catch (IOException ex) {
                NeoStructureMapper.LOGGER.error("Failed to list server ESS files", ex);
            }
        }
        root.add("serverFiles", files);
        root.add("files", files);
        return new OpenImportPayload(DiagramDataCodec.GSON.toJson(root));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
