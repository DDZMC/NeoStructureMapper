package com.neostructuremapper.export;

import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.data.MainSelection;
import com.neostructuremapper.data.SelectionStorage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class EssExporter {
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    private EssExporter() {
    }

    public static Path export(MainSelection selection) throws IOException {
        Path directory = SelectionStorage.exportDirectory();
        Files.createDirectories(directory);
        Path path = uniquePath(directory, baseName(selection), ".ess");
        Files.writeString(path, DiagramDataCodec.toJson(selection), StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
        return path;
    }

    public static Path uniquePath(Path directory, String baseName, String extension) throws IOException {
        String timestamp = LocalDateTime.now().format(FILE_TIME);
        Path path = directory.resolve(baseName + "-" + timestamp + extension);
        for (int index = 1; Files.exists(path); index++) {
            path = directory.resolve(baseName + "-" + timestamp + "-" + index + extension);
        }
        return path;
    }

    public static MainSelection importSelection(String fileName) throws IOException {
        String safeName = safeFileName(fileName);
        if (!safeName.toLowerCase(Locale.ROOT).endsWith(".ess")) {
            throw new IOException("Invalid ESS file extension");
        }
        Path path = SelectionStorage.exportDirectory().resolve(safeName);
        String json = Files.readString(path, StandardCharsets.UTF_8);
        return DiagramDataCodec.selectionFromJson(json);
    }

    public static String baseName(MainSelection selection) {
        return sanitize(selection.displayName() + "-#" + selection.id);
    }

    public static String safeFileName(String fileName) {
        return fileName.replace("..", "").replace('/', '_').replace('\\', '_');
    }

    private static String sanitize(String value) {
        return value.replaceAll("[\\\\/:*?\"<>|]", "_").replaceAll("\\s+", "_");
    }
}
