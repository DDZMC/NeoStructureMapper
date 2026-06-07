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
    public RichTextDocument richText = new RichTextDocument();
    public final List<GraffitiStroke> graffiti = new ArrayList<>();

    public BlockAnnotation(String pos) {
        this.pos = pos;
    }

    public boolean hasVisibleContent() {
        return !plainText().isBlank() || hasVisibleGraffiti();
    }

    public boolean hasVisibleGraffiti() {
        for (GraffitiStroke stroke : graffiti) {
            if (stroke.points.size() >= 2) {
                return true;
            }
        }
        return false;
    }

    public void removeInvisibleGraffiti() {
        graffiti.removeIf(stroke -> stroke.points.size() < 2);
    }

    public String plainText() {
        if (!richText.isBlank() || note.isBlank()) {
            return richText.plainText();
        }
        return note;
    }

    public void syncPlainText() {
        note = richText.plainText();
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("pos", pos);
        json.addProperty("note", note);
        json.addProperty("textColor", textColor);
        json.addProperty("bold", bold);
        json.addProperty("italic", italic);
        json.add("richText", richText.toJson());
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
        if (json.has("richText") && json.get("richText").isJsonArray()) {
            annotation.richText = RichTextDocument.fromJson(json.getAsJsonArray("richText"));
        } else if (!annotation.note.isEmpty()) {
            annotation.richText.setPlain(annotation.note, annotation.textColor, annotation.bold, annotation.italic);
        }
        if (json.has("graffiti") && json.get("graffiti").isJsonArray()) {
            for (var element : json.getAsJsonArray("graffiti")) {
                annotation.graffiti.add(GraffitiStroke.fromJson(element.getAsJsonObject()));
            }
        }
        return annotation;
    }
}
