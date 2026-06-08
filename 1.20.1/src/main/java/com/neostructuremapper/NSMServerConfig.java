package com.neostructuremapper;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.ForgeConfigSpec;

public final class NSMServerConfig {
    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.BooleanValue ENABLE_ESS_IMPORT;
    private static final ForgeConfigSpec.BooleanValue ALLOW_CLIENT_SERVER_ESS_IMPORT;
    private static final ForgeConfigSpec.BooleanValue REQUIRE_ADMIN_SELECTION_WAND;
    private static final ForgeConfigSpec.BooleanValue REQUIRE_ADMIN_STRUCTURE_DIAGRAM_OPEN;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("server");
        ENABLE_ESS_IMPORT = builder.comment("Whether ESS importing is enabled at all. Disabling this blocks both client-local and server-folder ESS imports.").define("enableEssImport", true);
        ALLOW_CLIENT_SERVER_ESS_IMPORT = builder.comment("Whether clients may list and import .ess files stored in the server expstrsch folder.").define("allowClientServerEssImport", false);
        REQUIRE_ADMIN_SELECTION_WAND = builder.comment("Whether only operators may create or delete main selections with the selection wand.").define("requireAdminSelectionWand", false);
        REQUIRE_ADMIN_STRUCTURE_DIAGRAM_OPEN = builder.comment("Whether only operators may open placed structure annotations.").define("requireAdminStructureDiagramOpen", false);
        builder.pop();
        SPEC = builder.build();
    }

    private NSMServerConfig() {
    }

    public static boolean isEssImportEnabled() {
        return ENABLE_ESS_IMPORT.get();
    }

    public static boolean canReadServerEssFiles(ServerPlayer player) {
        return isEssImportEnabled() && ALLOW_CLIENT_SERVER_ESS_IMPORT.get();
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
}
