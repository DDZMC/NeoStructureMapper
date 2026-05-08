package com.neostructuremapper.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;

public final class BlockAnnotation {
    public String pos;
    public String note = "";
    public String textColor = ChatFormatting.BLACK.getName();
    public boolean bold;
    public boolean italic;
    public final List<GraffitiStroke> graffiti = new ArrayList<>();

    public BlockAnnotation(String pos) {
        this.pos = pos;
    }

    public boolean hasVisibleContent() {
        return !note.isBlank() || !graffiti.isEmpty();
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("pos", pos);
        json.addProperty("note", note);
        json.addProperty("textColor", textColor);
        json.addProperty("bold", bold);
        json.addProperty("italic", italic);
        JsonArray array = new JsonArray();
        for (GraffitiStroke stroke : graffiti) {
            array.add(stroke.toJson());
        }
        json.add("graffiti", array);
        return json;
    }

    public static BlockAnnotation fromJson(JsonObject json) {
        BlockAnnotation annotation = new BlockAnnotation(json.get("pos").getAsString());
        if (json.has("note")) {
            annotation.note = json.get("note").getAsString();
        }
        if (json.has("textColor")) {
            annotation.textColor = json.get("textColor").getAsString();
        }
        if (json.has("bold")) {
            annotation.bold = json.get("bold").getAsBoolean();
        }
        if (json.has("italic")) {
            annotation.italic = json.get("italic").getAsBoolean();
        }
        if (json.has("graffiti") && json.get("graffiti").isJsonArray()) {
            for (var element : json.getAsJsonArray("graffiti")) {
                annotation.graffiti.add(GraffitiStroke.fromJson(element.getAsJsonObject()));
            }
        }
        return annotation;
    }
}
