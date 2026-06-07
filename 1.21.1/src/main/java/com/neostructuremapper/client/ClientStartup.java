package com.neostructuremapper.client;

import net.neoforged.neoforge.common.NeoForge;

public final class ClientStartup {
    private static boolean initialized;

    private ClientStartup() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        NeoForge.EVENT_BUS.register(ClientEvents.class);
    }
}
