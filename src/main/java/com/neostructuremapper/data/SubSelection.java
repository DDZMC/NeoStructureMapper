package com.neostructuremapper.data;

import com.google.gson.JsonObject;

public final class SubSelection {
    public int id;
    public String name;
    public SelectionBounds bounds;
    public int colorIndex;
    public int colorArgb;

    public SubSelection(int id, String name, SelectionBounds bounds, int colorIndex, int colorArgb) {
        this.id = id;
        this.name = name;
        this.bounds = bounds;
        this.colorIndex = colorIndex;
        this.colorArgb = colorArgb;
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("name", name);
        json.add("bounds", bounds.toJson());
        json.addProperty("colorIndex", colorIndex);
        json.addProperty("colorArgb", colorArgb);
        return json;
    }

    public static SubSelection fromJson(JsonObject json) {
        return new SubSelection(
                json.get("id").getAsInt(),
                json.get("name").getAsString(),
                SelectionBounds.fromJson(json.getAsJsonObject("bounds")),
                json.get("colorIndex").getAsInt(),
                json.get("colorArgb").getAsInt()
        );
    }
}
