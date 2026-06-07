package com.neostructuremapper.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

public final class GraffitiStroke {
    public int color;
    public float size;
    public final List<Point> points = new ArrayList<>();

    public GraffitiStroke(int color, float size) {
        this.color = color;
        this.size = size;
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("color", color);
        json.addProperty("size", size);
        JsonArray array = new JsonArray();
        for (Point point : points) {
            JsonObject item = new JsonObject();
            item.addProperty("x", point.x);
            item.addProperty("y", point.y);
            array.add(item);
        }
        json.add("points", array);
        return json;
    }

    public static GraffitiStroke fromJson(JsonObject json) {
        GraffitiStroke stroke = new GraffitiStroke(json.get("color").getAsInt(), json.get("size").getAsFloat());
        if (json.has("points") && json.get("points").isJsonArray()) {
            for (var element : json.getAsJsonArray("points")) {
                JsonObject point = element.getAsJsonObject();
                stroke.points.add(new Point(point.get("x").getAsFloat(), point.get("y").getAsFloat()));
            }
        }
        return stroke;
    }

    public record Point(float x, float y) {
    }
}
