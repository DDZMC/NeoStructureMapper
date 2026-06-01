package com.neostructuremapper;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class NSMConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue NOTE_PREVIEW_CHARACTERS;
    public static final ModConfigSpec.IntValue CONTENT_PREVIEW_ITEMS;
    public static final ModConfigSpec.IntValue PNG_CONTENT_ITEMS;
    public static final ModConfigSpec.BooleanValue PNG_SHOW_BLOCK_CONTENTS;
    public static final ModConfigSpec.BooleanValue PNG_SHOW_ANNOTATIONS;
    public static final ModConfigSpec.DoubleValue LAYER_MODE_GAP;
    public static final ModConfigSpec.DoubleValue LAYER_MODE_FOCUS_SHIFT;
    public static final ModConfigSpec.DoubleValue LAYER_TRANSPARENCY;
    public static final ModConfigSpec.EnumValue<PngMode> PNG_MODE;
    public static final ModConfigSpec.EnumValue<PngViewMode> PNG_VIEW_MODE;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("diagram");
        NOTE_PREVIEW_CHARACTERS = builder.comment("Maximum note characters shown in hover previews.").defineInRange("notePreviewCharacters", 25, 1, 512);
        CONTENT_PREVIEW_ITEMS = builder.comment("Maximum inventory item types shown in hover previews.").defineInRange("contentPreviewItems", 5, 1, 64);
        PNG_CONTENT_ITEMS = builder.comment("Maximum inventory item types shown in PNG annotations.").defineInRange("pngContentItems", 64, 1, 256);
        PNG_SHOW_BLOCK_CONTENTS = builder.comment("Whether PNG annotation boxes include captured block inventory contents.").define("showPngBlockContents", true);
        PNG_SHOW_ANNOTATIONS = builder.comment("Whether PNG exports draw annotation boxes and callout lines.").define("showPngAnnotations", true);
        LAYER_MODE_GAP = builder.comment("Extra vertical block gap between Y layers in layered blueprint mode.").defineInRange("layerModeGap", 1.0D, 0.0D, 16.0D);
        LAYER_MODE_FOCUS_SHIFT = builder.comment("Extra vertical block shift applied to layers above and below the focused Y layer.").defineInRange("layerModeFocusShift", 1.0D, 0.0D, 16.0D);
        LAYER_TRANSPARENCY = builder.comment("Alpha used for peeled and transparent model layers.").defineInRange("peeledLayerTransparency", 0.35D, 0.05D, 0.95D);
        PNG_MODE = builder.comment("PNG export rendering mode.").defineEnum("pngMode", PngMode.OPAQUE);
        PNG_VIEW_MODE = builder.comment("PNG export camera mode. FIXED uses an isometric view; CUSTOM uses the current GUI rotation.").defineEnum("pngViewMode", PngViewMode.FIXED);
        builder.pop();
        SPEC = builder.build();
    }

    private NSMConfig() {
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
