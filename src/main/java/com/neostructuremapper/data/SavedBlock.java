package com.neostructuremapper.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

public final class SavedBlock {
    public String pos;
    public String blockId;
    public String state;
    public int color;
    public final List<InventoryEntry> inventory = new ArrayList<>();

    public SavedBlock(String pos, String blockId, String state, int color) {
        this.pos = pos;
        this.blockId = blockId;
        this.state = state;
        this.color = color;
    }

    public BlockPos blockPos() {
        return PositionKey.parse(pos);
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("pos", pos);
        json.addProperty("blockId", blockId);
        json.addProperty("state", state);
        json.addProperty("color", color);
        JsonArray array = new JsonArray();
        for (InventoryEntry entry : inventory) {
            array.add(entry.toJson());
        }
        json.add("inventory", array);
        return json;
    }

    public static SavedBlock fromJson(JsonObject json) {
        SavedBlock block = new SavedBlock(
                json.get("pos").getAsString(),
                json.get("blockId").getAsString(),
                json.get("state").getAsString(),
                json.get("color").getAsInt()
        );
        if (json.has("inventory") && json.get("inventory").isJsonArray()) {
            for (var element : json.getAsJsonArray("inventory")) {
                block.inventory.add(InventoryEntry.fromJson(element.getAsJsonObject()));
            }
        }
        return block;
    }
}
