package com.hunterbuddy.behavior.hunter;

record HunterPassageZone(HunterDimension dimension, int chunkX, int chunkZ, int radius) {
    boolean contains(HunterDimension other, int x, int z) {
        return other == dimension && Math.hypot(x - chunkX, z - chunkZ) <= radius;
    }

    String describe() { return "dim=" + dimension + " chunk=" + chunkX + "," + chunkZ + " radius=" + radius; }
}
