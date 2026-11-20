package com.hunterbuddy.behavior.hunter.perception.chunks;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public interface HunterChunkFlags {
    boolean old(int x, int z, HunterDimension dimension);
    boolean fresh(int x, int z, HunterDimension dimension);
    boolean stored(int x, int z, HunterDimension dimension);
    default boolean mapOpen() { return false; }
    default int reliableRegions() { return Integer.MAX_VALUE; }
}
