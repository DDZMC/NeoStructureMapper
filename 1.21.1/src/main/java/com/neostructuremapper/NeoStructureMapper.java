package com.neostructuremapper;

import com.mojang.logging.LogUtils;
import com.neostructuremapper.event.CommonEvents;
import com.neostructuremapper.network.ModNetworking;
import com.neostructuremapper.registry.ModBlocks;
import com.neostructuremapper.registry.ModCreativeTabs;
import com.neostructuremapper.registry.ModItems;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(NeoStructureMapper.MOD_ID)
public final class NeoStructureMapper {
    public static final String MOD_ID = "neostructuremapper";
    public static final String MOD_NAME = "Neo Structure Mapper";
    public static final Logger LOGGER = LogUtils.getLogger();

    public NeoStructureMapper(IEventBus modEventBus, ModContainer modContainer) {
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModCreativeTabs.CREATIVE_TABS.register(modEventBus);
        modEventBus.addListener(ModNetworking::register);
        modContainer.registerConfig(ModConfig.Type.SERVER, NSMServerConfig.SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, NSMClientConfig.SPEC);
        NeoForge.EVENT_BUS.register(CommonEvents.class);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            initClient();
        }
    }

    private static void initClient() {
        try {
            Class.forName("com.neostructuremapper.client.ClientStartup").getMethod("init").invoke(null);
        } catch (ReflectiveOperationException ex) {
            LOGGER.error("Failed to initialize Neo Structure Mapper client hooks", ex);
        }
    }
}
