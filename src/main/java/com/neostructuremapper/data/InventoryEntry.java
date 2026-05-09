package com.neostructuremapper.data;

import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public record InventoryEntry(String itemId, int count) {
    public ItemStack toStack() {
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        if (item == Items.AIR) {
            return ItemStack.EMPTY;
        }
        return new ItemStack(item, Math.max(1, count));
    }

    public String displayName() {
        ItemStack stack = toStack();
        return stack.isEmpty() ? itemId : stack.getHoverName().getString();
    }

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
