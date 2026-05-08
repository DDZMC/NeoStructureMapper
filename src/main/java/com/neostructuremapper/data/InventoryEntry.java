package com.neostructuremapper.data;

import com.google.gson.JsonObject;

public record InventoryEntry(String itemId, int count) {
    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("itemId", itemId);
        json.addProperty("count", count);
        return json;
    }

    public static InventoryEntry fromJson(JsonObject json) {
        return new InventoryEntry(json.get("itemId").getAsString(), json.get("count").getAsInt());
    }
}
