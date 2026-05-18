package com.neostructuremapper.data;

import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;

public final class SubSelection {
    private static final String LEGACY_DEFAULT_PREFIX = "\u5b50\u9009\u533a #";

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

    public static String defaultName(int id) {
        return "Sub Selection #" + id;
    }

    public String displayName() {
        return hasDefaultName() ? defaultName(id) : name;
    }

    public Component displayComponent() {
        return hasDefaultName() ? Component.translatable("selection.neostructuremapper.sub.default", String.valueOf(id)) : Component.literal(name);
    }

    public boolean hasDefaultName() {
        return name == null || name.isBlank() || name.equals(defaultName(id)) || name.equals(LEGACY_DEFAULT_PREFIX + id);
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
