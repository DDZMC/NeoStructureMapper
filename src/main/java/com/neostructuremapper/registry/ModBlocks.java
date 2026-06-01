package com.neostructuremapper.registry;

import com.neostructuremapper.NeoStructureMapper;
import com.neostructuremapper.block.StructureDiagramBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(NeoStructureMapper.MOD_ID);

    public static final DeferredBlock<Block> STRUCTURE_DIAGRAM_BLOCK = BLOCKS.register(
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
