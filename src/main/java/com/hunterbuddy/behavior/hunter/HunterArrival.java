package com.hunterbuddy.behavior.hunter;

public record HunterArrival(int chunkX, int chunkZ) {
    public int blockX() {
        return chunkX * 16 + 8;
    }

    public int blockZ() {
        return chunkZ * 16 + 8;
    }

    public String describe() {
        return chunkX + "," + chunkZ;
    }
}
