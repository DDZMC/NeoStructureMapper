package com.neostructuremapper.registry;

import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.item.PortableDiagramItem;
import com.neostructuremapper.item.SelectionWandItem;
import com.neostructuremapper.item.StructureDiagramItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, NeoStructureMapper.MOD_ID);

    public static final RegistryObject<Item> SELECTION_WAND = ITEMS.register("selection_wand", () -> new SelectionWandItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> STRUCTURE_DIAGRAM = ITEMS.register("structure_diagram", () -> new StructureDiagramItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> PORTABLE_DIAGRAM = ITEMS.register("portable_diagram", () -> new PortableDiagramItem(new Item.Properties().stacksTo(1)));

    private ModItems() {
    }
}
