package com.neostructuremapper.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;

public final class SelectionDatabase {
    public int nextMainId = 1;
    public final Map<Integer, MainSelection> selections = new LinkedHashMap<>();

    public MainSelection add(String dimension, SelectionBounds bounds) {
        int id = nextMainId++;
        MainSelection selection = new MainSelection(id, MainSelection.defaultName(id), dimension, bounds);
        selections.put(id, selection);
        return selection;
    }

    public MainSelection get(int id) {
        return selections.get(id);
    }

    public MainSelection containing(BlockPos pos) {
        for (MainSelection selection : selections.values()) {
            if (selection.bounds.contains(pos)) {
                return selection;
            }
        }
        return null;
    }

    public boolean removeContaining(BlockPos pos) {
        MainSelection selection = containing(pos);
        if (selection == null) {
            return false;
        }
        selections.remove(selection.id);
        return true;
    }

    public Collection<MainSelection> all() {
        return selections.values();
    }

    public SelectionDatabase intersectingView(MainSelection source) {
        SelectionDatabase view = new SelectionDatabase();
        view.nextMainId = nextMainId;
        for (MainSelection candidate : selections.values()) {
            if (candidate.id != source.id && candidate.bounds.intersectsStrict(source.bounds)) {
                view.selections.put(candidate.id, candidate);
            }
        }
        return view;
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("dataVersion", DiagramDataCodec.CURRENT_DATA_VERSION);
        json.addProperty("nextMainId", nextMainId);
        JsonArray array = new JsonArray();
        for (MainSelection selection : selections.values()) {
            array.add(selection.toJson());
        }
        json.add("selections", array);
        return json;
    }

    public static SelectionDatabase fromJson(JsonObject json) {
        SelectionDatabase database = new SelectionDatabase();
        if (json.has("nextMainId")) {
            database.nextMainId = json.get("nextMainId").getAsInt();
        }
        if (json.has("selections") && json.get("selections").isJsonArray()) {
            for (var element : json.getAsJsonArray("selections")) {
                MainSelection selection = MainSelection.fromJson(element.getAsJsonObject());
                database.selections.put(selection.id, selection);
                database.nextMainId = Math.max(database.nextMainId, selection.id + 1);
            }
        }
        return database;
    }
}
