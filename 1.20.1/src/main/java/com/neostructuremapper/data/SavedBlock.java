package com.neostructuremapper.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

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

    public BlockState blockState() {
        ResourceLocation id = ResourceLocation.tryParse(blockId);
        Block block = id == null ? Blocks.AIR : BuiltInRegistries.BLOCK.get(id);
        BlockState blockState = block.defaultBlockState();
        int open = state.indexOf('[');
        int close = state.lastIndexOf(']');
        if (open < 0 || close <= open) {
            return blockState;
        }
        String[] properties = state.substring(open + 1, close).split(",");
        for (String propertyText : properties) {
            String[] pair = propertyText.split("=", 2);
            if (pair.length != 2) {
                continue;
            }
            Property<?> property = block.getStateDefinition().getProperty(pair[0]);
            if (property != null) {
                blockState = setProperty(blockState, property, pair[1]);
            }
        }
        return blockState;
    }

    private static <T extends Comparable<T>> BlockState setProperty(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(found -> state.setValue(property, found)).orElse(state);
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
