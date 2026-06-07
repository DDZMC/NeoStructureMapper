package com.neostructuremapper.client;

import net.minecraftforge.common.MinecraftForge;

public final class ClientStartup {
    private static boolean initialized;

    private ClientStartup() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        MinecraftForge.EVENT_BUS.register(ClientEvents.class);
    }
}
