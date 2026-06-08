package com.neostructuremapper;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraft.server.level.ServerPlayer;

public final class NSMConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue ALLOW_CLIENT_SERVER_ESS_IMPORT;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_ADMIN_SELECTION_WAND;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_ADMIN_STRUCTURE_DIAGRAM_OPEN;
    public static final int NOTE_PREVIEW_CHARACTERS = 25;
    public static final int CONTENT_PREVIEW_ITEMS = 5;
    public static final int PNG_CONTENT_ITEMS = 64;
    public static final boolean PNG_SHOW_BLOCK_CONTENTS = true;
    public static final boolean PNG_SHOW_ANNOTATIONS = true;
    public static final float LAYER_MODE_GAP = 1.0F;
    public static final float LAYER_MODE_FOCUS_SHIFT = 1.0F;
    public static final float LAYER_TRANSPARENCY = 0.35F;
    public static final PngMode PNG_MODE = PngMode.OPAQUE;
    public static final PngViewMode PNG_VIEW_MODE = PngViewMode.FIXED;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("server");
        ALLOW_CLIENT_SERVER_ESS_IMPORT = builder.comment("Whether clients may list and import .ess files stored in the server expstrsch folder.").define("allowClientServerEssImport", false);
        REQUIRE_ADMIN_SELECTION_WAND = builder.comment("Whether only operators may create or delete main selections with the selection wand.").define("requireAdminSelectionWand", false);
        REQUIRE_ADMIN_STRUCTURE_DIAGRAM_OPEN = builder.comment("Whether only operators may open placed structure annotations.").define("requireAdminStructureDiagramOpen", false);
        builder.pop();
        SPEC = builder.build();
    }

    private NSMConfig() {
    }

    public static boolean canReadServerEssFiles(ServerPlayer player) {
        return ALLOW_CLIENT_SERVER_ESS_IMPORT.get();
    }

    public static boolean canUseSelectionWand(ServerPlayer player) {
        return !REQUIRE_ADMIN_SELECTION_WAND.get() || isAdmin(player);
    }

    public static boolean canOpenStructureDiagram(ServerPlayer player) {
        return !REQUIRE_ADMIN_STRUCTURE_DIAGRAM_OPEN.get() || isAdmin(player);
    }

    private static boolean isAdmin(ServerPlayer player) {
        return player.hasPermissions(2);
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
