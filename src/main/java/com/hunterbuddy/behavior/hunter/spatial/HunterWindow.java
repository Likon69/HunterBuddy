package com.hunterbuddy.behavior.hunter.spatial;

public record HunterWindow(int minX, int minZ, int maxX, int maxZ) {
    public int centerX() {
        return Math.floorDiv(minX + maxX, 2);
    }

    public int centerZ() {
        return Math.floorDiv(minZ + maxZ, 2);
    }

    public int minChunkX() {
        return Math.floorDiv(minX, 16);
    }

    public int minChunkZ() {
        return Math.floorDiv(minZ, 16);
    }

    public int maxChunkX() {
        return Math.floorDiv(maxX, 16);
    }

    public int maxChunkZ() {
        return Math.floorDiv(maxZ, 16);
    }

    public boolean valid() {
        return minX <= maxX && minZ <= maxZ;
    }

    public boolean contains(double x, double z) {
        int blockX = (int) Math.floor(x);
        int blockZ = (int) Math.floor(z);
        return blockX >= minX && blockX <= maxX && blockZ >= minZ && blockZ <= maxZ;
    }

    public boolean intersectsChunk(int chunkX, int chunkZ) {
        return chunkX >= minChunkX() && chunkX <= maxChunkX() && chunkZ >= minChunkZ() && chunkZ <= maxChunkZ();
    }

    public HunterWindow union(HunterWindow other) {
        return new HunterWindow(Math.min(minX, other.minX), Math.min(minZ, other.minZ),
            Math.max(maxX, other.maxX), Math.max(maxZ, other.maxZ));
    }

    public String describe() {
        return minX + ".." + maxX + "," + minZ + ".." + maxZ;
    }
}
