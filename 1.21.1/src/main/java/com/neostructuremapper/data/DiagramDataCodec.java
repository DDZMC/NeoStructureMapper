package com.neostructuremapper.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public final class DiagramDataCodec {
    public static final int CURRENT_DATA_VERSION = 1;
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String DATA_KEY = "NeoStructureMapperDiagram";

    private DiagramDataCodec() {
    }

    public static String toJson(MainSelection selection) {
        return GSON.toJson(selection.toJson());
    }

    public static MainSelection selectionFromJson(String json) {
        return MainSelection.fromJson(JsonParser.parseString(json).getAsJsonObject());
    }

    public static String databaseToJson(SelectionDatabase database) {
        return GSON.toJson(database.toJson());
    }

    public static SelectionDatabase databaseFromJson(String json) {
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        return SelectionDatabase.fromJson(object);
    }

    public static void writePortable(ItemStack stack, MainSelection selection) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putString(DATA_KEY, toJson(selection));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.CUSTOM_NAME, Component.translatable("item.neostructuremapper.portable_diagram.named", selection.displayComponent()));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, Boolean.TRUE);
    }

    public static Optional<MainSelection> readPortable(ItemStack stack) {
        CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = data.copyTag();
        if (!tag.contains(DATA_KEY)) {
            return Optional.empty();
        }
        try {
            return Optional.of(selectionFromJson(tag.getString(DATA_KEY)));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }
}
