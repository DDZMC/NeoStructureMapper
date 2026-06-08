package com.neostructuremapper;

import net.minecraftforge.common.ForgeConfigSpec;

public final class NSMClientConfig {
    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.IntValue NOTE_PREVIEW_CHARACTERS;
    private static final ForgeConfigSpec.IntValue CONTENT_PREVIEW_ITEMS;
    private static final ForgeConfigSpec.IntValue PNG_CONTENT_ITEMS;
    private static final ForgeConfigSpec.BooleanValue PNG_SHOW_BLOCK_CONTENTS;
    private static final ForgeConfigSpec.BooleanValue PNG_SHOW_ANNOTATIONS;
    private static final ForgeConfigSpec.DoubleValue LAYER_MODE_GAP;
    private static final ForgeConfigSpec.DoubleValue LAYER_MODE_FOCUS_SHIFT;
    private static final ForgeConfigSpec.DoubleValue LAYER_TRANSPARENCY;
    private static final ForgeConfigSpec.EnumValue<PngMode> PNG_MODE;
    private static final ForgeConfigSpec.EnumValue<PngViewMode> PNG_VIEW_MODE;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("client");
        NOTE_PREVIEW_CHARACTERS = builder.comment("Maximum characters shown in block note hover previews.").defineInRange("notePreviewCharacters", 25, 1, 4096);
        CONTENT_PREVIEW_ITEMS = builder.comment("Maximum inventory entries shown in GUI block hover previews.").defineInRange("contentPreviewItems", 5, 1, 256);
        PNG_CONTENT_ITEMS = builder.comment("Maximum inventory entries shown in PNG annotation callouts.").defineInRange("pngContentItems", 64, 0, 4096);
        PNG_SHOW_BLOCK_CONTENTS = builder.comment("Whether PNG annotation callouts include block inventory contents.").define("pngShowBlockContents", true);
        PNG_SHOW_ANNOTATIONS = builder.comment("Whether PNG exports include annotation callouts.").define("pngShowAnnotations", true);
        LAYER_MODE_GAP = builder.comment("Vertical gap, in block units, between separated layers in layered previews.").defineInRange("layerModeGap", 1.0D, 0.0D, 16.0D);
        LAYER_MODE_FOCUS_SHIFT = builder.comment("Extra vertical shift, in block units, around the focused layer.").defineInRange("layerModeFocusShift", 1.0D, 0.0D, 16.0D);
        LAYER_TRANSPARENCY = builder.comment("Alpha used for faded blocks in layered, peeled, onion, and noted previews.").defineInRange("layerTransparency", 0.35D, 0.0D, 1.0D);
        PNG_MODE = builder.comment("PNG model rendering mode: OPAQUE, NOTED, or ONION.").defineEnum("pngMode", PngMode.OPAQUE);
        PNG_VIEW_MODE = builder.comment("PNG view mode: FIXED uses the default isometric angle, CUSTOM uses the current GUI angle.").defineEnum("pngViewMode", PngViewMode.FIXED);
        builder.pop();
        SPEC = builder.build();
    }

    private NSMClientConfig() {
    }

    public static int notePreviewCharacters() {
        return NOTE_PREVIEW_CHARACTERS.get();
    }

    public static int contentPreviewItems() {
        return CONTENT_PREVIEW_ITEMS.get();
    }

    public static int pngContentItems() {
        return PNG_CONTENT_ITEMS.get();
    }

    public static boolean pngShowBlockContents() {
        return PNG_SHOW_BLOCK_CONTENTS.get();
    }

    public static boolean pngShowAnnotations() {
        return PNG_SHOW_ANNOTATIONS.get();
    }

    public static float layerModeGap() {
        return LAYER_MODE_GAP.get().floatValue();
    }

    public static float layerModeFocusShift() {
        return LAYER_MODE_FOCUS_SHIFT.get().floatValue();
    }

    public static float layerTransparency() {
        return LAYER_TRANSPARENCY.get().floatValue();
    }

    public static PngMode pngMode() {
        return PNG_MODE.get();
    }

    public static PngViewMode pngViewMode() {
        return PNG_VIEW_MODE.get();
    }

    public enum PngMode {
        OPAQUE,
        NOTED,
        ONION
    }

    public enum PngViewMode {
        FIXED,
        CUSTOM
    }
}
