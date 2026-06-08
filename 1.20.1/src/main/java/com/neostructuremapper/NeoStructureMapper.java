package com.neostructuremapper;

import com.mojang.logging.LogUtils;
import com.neostructuremapper.event.CommonEvents;
import com.neostructuremapper.network.ModNetworking;
import com.neostructuremapper.registry.ModBlocks;
import com.neostructuremapper.registry.ModCreativeTabs;
import com.neostructuremapper.registry.ModItems;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

@Mod(NeoStructureMapper.MOD_ID)
public final class NeoStructureMapper {
    public static final String MOD_ID = "neostructuremapper";
    public static final String MOD_NAME = "Neo Structure Mapper";
    public static final Logger LOGGER = LogUtils.getLogger();

    public NeoStructureMapper() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModCreativeTabs.CREATIVE_TABS.register(modEventBus);
        ModNetworking.register();
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, NSMServerConfig.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, NSMClientConfig.SPEC);
        MinecraftForge.EVENT_BUS.register(CommonEvents.class);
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
