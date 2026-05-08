package com.neostructuremapper.data;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

public final class SelectionAlgorithms {
    public static final int[] DYE_COLORS = {
            0xFFFFFFFF, 0xFFFF8C1A, 0xFFFF55FF, 0xFF55AAFF,
            0xFFFFFF55, 0xFF55FF55, 0xFFFF99BB, 0xFF555555,
            0xFFAAAAAA, 0xFF00AAAA, 0xFFAA00AA, 0xFF5555FF,
            0xFF8B5A2B, 0xFF00AA00, 0xFFFF5555, 0xFF111111
    };

    private static final int[][] NEIGHBORS = {
            {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
    };

    private SelectionAlgorithms() {
    }

    public static int dyeColor(int index) {
        return DYE_COLORS[Math.floorMod(index, DYE_COLORS.length)];
    }

    public static int blockColor(BlockState state, BlockGetter level, BlockPos pos) {
        int color = state.getMapColor(level, pos).col;
        if ((color & 0x00FFFFFF) == 0) {
            color = 0x8A8A8A;
        }
        return 0xFF000000 | (color & 0x00FFFFFF);
    }

    public static List<SavedBlock> sortedForIsometric(Collection<SavedBlock> blocks) {
        List<SavedBlock> list = new ArrayList<>(blocks);
        list.sort(Comparator.comparingInt((SavedBlock block) -> {
            BlockPos pos = block.blockPos();
            return pos.getX() + pos.getZ() + pos.getY();
        }).thenComparingInt(block -> block.blockPos().getY()));
        return list;
    }

    public static Map<String, Integer> shellDepths(Collection<SavedBlock> blocks) {
        Set<String> remaining = new HashSet<>();
        for (SavedBlock block : blocks) {
            remaining.add(block.pos);
        }
        Map<String, Integer> depths = new HashMap<>();
        int depth = 0;
        while (!remaining.isEmpty()) {
            List<String> exposed = new ArrayList<>();
            for (String key : remaining) {
                if (isExposed(key, remaining)) {
                    exposed.add(key);
                }
            }
            if (exposed.isEmpty()) {
                exposed.addAll(remaining);
            }
            for (String key : exposed) {
                depths.put(key, depth);
                remaining.remove(key);
            }
            depth++;
        }
        return depths;
    }

    public static int maxDepth(Map<String, Integer> depths) {
        int max = 0;
        for (int value : depths.values()) {
            max = Math.max(max, value);
        }
        return max;
    }

    public static List<SubSelection> subSelectionsAt(MainSelection selection, String posKey) {
        BlockPos pos = PositionKey.parse(posKey);
        List<SubSelection> found = new ArrayList<>();
        for (SubSelection subSelection : selection.subSelections) {
            if (subSelection.bounds.contains(pos)) {
                found.add(subSelection);
            }
        }
        return found;
    }

    public static List<String> wrappedLines(String text, int maxCharacters) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return lines;
        }
        for (String rawLine : text.split("\\R", -1)) {
            String current = rawLine;
            while (current.length() > maxCharacters) {
                lines.add(current.substring(0, maxCharacters));
                current = current.substring(maxCharacters);
            }
            lines.add(current);
        }
        return lines;
    }

    public static String shorten(String value, int maxCharacters) {
        if (value == null || value.length() <= maxCharacters) {
            return value == null ? "" : value;
        }
        return value.substring(0, Math.max(0, maxCharacters - 1)) + "…";
    }

    private static boolean isExposed(String key, Set<String> remaining) {
        BlockPos pos = PositionKey.parse(key);
        for (int[] neighbor : NEIGHBORS) {
            String neighborKey = (pos.getX() + neighbor[0]) + "," + (pos.getY() + neighbor[1]) + "," + (pos.getZ() + neighbor[2]);
            if (!remaining.contains(neighborKey)) {
                return true;
            }
        }
        return false;
    }

}
