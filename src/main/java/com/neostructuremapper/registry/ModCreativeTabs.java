package com.neostructuremapper.registry;

import com.neostructuremapper.NeoStructureMapper;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, NeoStructureMapper.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = CREATIVE_TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.neostructuremapper"))
            .icon(() -> ModItems.SELECTION_WAND.get().getDefaultInstance())
            .displayItems((parameters, output) -> {
                output.accept(ModItems.SELECTION_WAND.get());
                output.accept(ModItems.STRUCTURE_DIAGRAM.get());
                output.accept(ModItems.PORTABLE_DIAGRAM.get());
            })
            .build());

    private ModCreativeTabs() {
    }
}
