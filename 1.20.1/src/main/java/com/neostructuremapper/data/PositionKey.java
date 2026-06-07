package com.neostructuremapper.data;

import net.minecraft.core.BlockPos;

public final class PositionKey {
    private PositionKey() {
    }

    public static String of(BlockPos pos) {
        return pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    public static BlockPos parse(String key) {
        String[] parts = key.split(",", 3);
        if (parts.length != 3) {
            return BlockPos.ZERO;
        }
        try {
            return new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        } catch (NumberFormatException ex) {
            return BlockPos.ZERO;
        }
    }
}
