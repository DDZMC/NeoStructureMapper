package com.neostructuremapper.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

public final class RichTextDocument {
    private final List<Glyph> glyphs = new ArrayList<>();

    public int length() {
        return glyphs.size();
    }

    public boolean isBlank() {
        return plainText().isBlank();
    }

    public String plainText() {
        StringBuilder builder = new StringBuilder(glyphs.size());
        for (Glyph glyph : glyphs) {
            builder.append(glyph.value);
        }
        return builder.toString();
    }

    public List<Glyph> glyphs() {
        return glyphs;
    }

    public void clear() {
        glyphs.clear();
    }

    public void setPlain(String text, String color, boolean bold, boolean italic) {
        glyphs.clear();
        insert(0, text == null ? "" : text, color, bold, italic);
    }

    public void insert(int index, String text, String color, boolean bold, boolean italic) {
        int safeIndex = Math.max(0, Math.min(index, glyphs.size()));
        int offset = 0;
        for (int i = 0; i < text.length(); i++) {
            glyphs.add(safeIndex + offset, new Glyph(text.charAt(i), color, bold, italic));
            offset++;
        }
    }

    public boolean removeBefore(int index) {
        if (index <= 0 || index > glyphs.size()) {
            return false;
        }
        glyphs.remove(index - 1);
        return true;
    }

    public boolean removeAt(int index) {
        if (index < 0 || index >= glyphs.size()) {
            return false;
        }
        glyphs.remove(index);
        return true;
    }

    public MutableComponent asComponent(int limit, boolean ellipsis) {
        MutableComponent component = Component.empty();
        int count = Math.min(limit, glyphs.size());
        for (int i = 0; i < count; i++) {
            component.append(glyphs.get(i).component());
        }
        if (ellipsis && glyphs.size() > limit) {
            component.append(Component.literal("…"));
        }
        return component;
    }

    public JsonArray toJson() {
        JsonArray array = new JsonArray();
        for (Glyph glyph : glyphs) {
            JsonObject item = new JsonObject();
            item.addProperty("value", String.valueOf(glyph.value));
            item.addProperty("color", glyph.color);
            item.addProperty("bold", glyph.bold);
            item.addProperty("italic", glyph.italic);
            array.add(item);
        }
        return array;
    }

    public static RichTextDocument fromJson(JsonArray array) {
        RichTextDocument document = new RichTextDocument();
        for (var element : array) {
            JsonObject item = element.getAsJsonObject();
            String value = item.has("value") ? item.get("value").getAsString() : "";
            if (value.isEmpty()) {
                continue;
            }
            String color = item.has("color") ? item.get("color").getAsString() : ChatFormatting.BLACK.getName();
            boolean bold = item.has("bold") && item.get("bold").getAsBoolean();
            boolean italic = item.has("italic") && item.get("italic").getAsBoolean();
            document.glyphs.add(new Glyph(value.charAt(0), color, bold, italic));
        }
        return document;
    }

    public record Glyph(char value, String color, boolean bold, boolean italic) {
        public Component component() {
            ChatFormatting formatting = ChatFormatting.getByName(color);
            Style style = Style.EMPTY.withBold(bold).withItalic(italic);
            if (formatting != null) {
                style = style.withColor(formatting);
            }
            return Component.literal(String.valueOf(value)).withStyle(style);
        }

        public int argb() {
            ChatFormatting formatting = ChatFormatting.getByName(color);
            Integer rgb = formatting == null ? null : formatting.getColor();
            return rgb == null ? 0xFF202020 : 0xFF000000 | rgb;
        }
    }
}
