package com.neostructuremapper.data;

import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;

public record SelectionBounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    public static SelectionBounds between(BlockPos a, BlockPos b) {
        return new SelectionBounds(
                Math.min(a.getX(), b.getX()),
                Math.min(a.getY(), b.getY()),
                Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()),
                Math.max(a.getY(), b.getY()),
                Math.max(a.getZ(), b.getZ())
        );
    }

    public boolean contains(BlockPos pos) {
        return pos.getX() >= minX && pos.getX() <= maxX
                && pos.getY() >= minY && pos.getY() <= maxY
                && pos.getZ() >= minZ && pos.getZ() <= maxZ;
    }

    public boolean contains(SelectionBounds other) {
        return other.minX >= minX && other.maxX <= maxX
                && other.minY >= minY && other.maxY <= maxY
                && other.minZ >= minZ && other.maxZ <= maxZ;
    }

    public boolean containsKey(String key) {
        return contains(PositionKey.parse(key));
    }

    public boolean intersectsStrict(SelectionBounds other) {
        return minX <= other.maxX && maxX >= other.minX
                && minY <= other.maxY && maxY >= other.minY
                && minZ <= other.maxZ && maxZ >= other.minZ;
    }

    public SelectionBounds union(SelectionBounds other) {
        return new SelectionBounds(
                Math.min(minX, other.minX),
                Math.min(minY, other.minY),
                Math.min(minZ, other.minZ),
                Math.max(maxX, other.maxX),
                Math.max(maxY, other.maxY),
                Math.max(maxZ, other.maxZ)
        );
    }

    public int sizeX() {
        return maxX - minX + 1;
    }

    public int sizeY() {
        return maxY - minY + 1;
    }

    public int sizeZ() {
        return maxZ - minZ + 1;
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("minX", minX);
        json.addProperty("minY", minY);
        json.addProperty("minZ", minZ);
        json.addProperty("maxX", maxX);
        json.addProperty("maxY", maxY);
        json.addProperty("maxZ", maxZ);
        return json;
    }

    public static SelectionBounds fromJson(JsonObject json) {
        return new SelectionBounds(
                json.get("minX").getAsInt(),
                json.get("minY").getAsInt(),
                json.get("minZ").getAsInt(),
                json.get("maxX").getAsInt(),
                json.get("maxY").getAsInt(),
                json.get("maxZ").getAsInt()
        );
    }
}
