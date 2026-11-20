package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public record HunterPassageZone(HunterDimension dimension, int chunkX, int chunkZ, int radius) {
    public boolean contains(HunterDimension other, int x, int z) {
        return other == dimension && Math.hypot(x - chunkX, z - chunkZ) <= radius;
    }

    public String describe() { return "dim=" + dimension + " chunk=" + chunkX + "," + chunkZ + " radius=" + radius; }
}
