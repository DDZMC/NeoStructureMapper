package com.neostructuremapper.registry;

import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.block.StructureDiagramBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, NeoStructureMapper.MOD_ID);

    public static final RegistryObject<Block> STRUCTURE_DIAGRAM_BLOCK = BLOCKS.register(
            "structure_diagram",
            () -> new StructureDiagramBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BROWN)
                    .strength(0.25F)
                    .noCollission()
                    .noOcclusion()
                    .sound(SoundType.WOOD))
    );

    private ModBlocks() {
    }
}
