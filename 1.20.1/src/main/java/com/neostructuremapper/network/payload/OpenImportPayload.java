package com.neostructuremapper.network.payload;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.data.SelectionStorage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.network.FriendlyByteBuf;

public record OpenImportPayload(String json) {
    public static void encode(OpenImportPayload payload, FriendlyByteBuf buffer) {
        buffer.writeUtf(payload.json, PayloadLimits.ACTION_JSON);
    }

    public static OpenImportPayload decode(FriendlyByteBuf buffer) {
        return new OpenImportPayload(buffer.readUtf(PayloadLimits.ACTION_JSON));
    }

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

}
