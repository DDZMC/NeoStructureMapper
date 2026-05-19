package com.neostructuremapper.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;

public final class MainSelection {
    private static final String LEGACY_DEFAULT_PREFIX = "\u4e3b\u9009\u533a #";

    public int id;
    public String name;
    public String dimension;
    public SelectionBounds bounds;
    public int nextSubId = 1;
    public final List<SubSelection> subSelections = new ArrayList<>();
    public final Map<String, BlockAnnotation> annotations = new LinkedHashMap<>();
    public final Map<String, SavedBlock> blocks = new LinkedHashMap<>();

    public MainSelection(int id, String name, String dimension, SelectionBounds bounds) {
        this.id = id;
        this.name = name;
        this.dimension = dimension;
        this.bounds = bounds;
    }

    public static String defaultName(int id) {
        return "Main Selection #" + id;
    }

    public String displayName() {
        return hasDefaultName() ? defaultName(id) : name;
    }

    public Component displayComponent() {
        return hasDefaultName() ? Component.translatable("selection.neostructuremapper.main.default", String.valueOf(id)) : Component.literal(name);
    }

    public boolean hasDefaultName() {
        return name == null || name.isBlank() || name.equals(defaultName(id)) || name.equals(LEGACY_DEFAULT_PREFIX + id);
    }

    public BlockAnnotation annotationFor(String pos) {
        return annotations.computeIfAbsent(pos, BlockAnnotation::new);
    }

    public void putAnnotation(BlockAnnotation annotation) {
        if (annotation.hasVisibleContent()) {
            annotations.put(annotation.pos, annotation);
        } else {
            annotations.remove(annotation.pos);
        }
    }

    public SubSelection addSubSelection(SelectionBounds newBounds, int colorIndex, int colorArgb) {
        int id = nextSubId++;
        SubSelection created = new SubSelection(id, SubSelection.defaultName(id), newBounds, colorIndex, colorArgb);
        subSelections.add(created);
        return created;
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("dataVersion", DiagramDataCodec.CURRENT_DATA_VERSION);
        json.addProperty("id", id);
        json.addProperty("name", name);
        json.addProperty("dimension", dimension);
        json.add("bounds", bounds.toJson());
        json.addProperty("nextSubId", nextSubId);
        JsonArray subArray = new JsonArray();
        for (SubSelection subSelection : subSelections) {
            subArray.add(subSelection.toJson());
        }
        json.add("subSelections", subArray);
        JsonArray noteArray = new JsonArray();
        for (BlockAnnotation annotation : annotations.values()) {
            noteArray.add(annotation.toJson());
        }
        json.add("annotations", noteArray);
        JsonArray blockArray = new JsonArray();
        for (SavedBlock block : blocks.values()) {
            blockArray.add(block.toJson());
        }
        json.add("blocks", blockArray);
        return json;
    }

    public static MainSelection fromJson(JsonObject json) {
        MainSelection selection = new MainSelection(
                json.get("id").getAsInt(),
                json.get("name").getAsString(),
                json.get("dimension").getAsString(),
                SelectionBounds.fromJson(json.getAsJsonObject("bounds"))
        );
        if (json.has("nextSubId")) {
            selection.nextSubId = json.get("nextSubId").getAsInt();
        }
        if (json.has("subSelections") && json.get("subSelections").isJsonArray()) {
            for (var element : json.getAsJsonArray("subSelections")) {
                SubSelection subSelection = SubSelection.fromJson(element.getAsJsonObject());
                selection.subSelections.add(subSelection);
                selection.nextSubId = Math.max(selection.nextSubId, subSelection.id + 1);
            }
        }
        if (json.has("annotations") && json.get("annotations").isJsonArray()) {
            for (var element : json.getAsJsonArray("annotations")) {
                BlockAnnotation annotation = BlockAnnotation.fromJson(element.getAsJsonObject());
                selection.annotations.put(annotation.pos, annotation);
            }
        }
        if (json.has("blocks") && json.get("blocks").isJsonArray()) {
            for (var element : json.getAsJsonArray("blocks")) {
                SavedBlock block = SavedBlock.fromJson(element.getAsJsonObject());
                selection.blocks.put(block.pos, block);
            }
        }
        return selection;
    }
}
