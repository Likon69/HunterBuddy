package com.hunterbuddy.behavior.hunter;

public interface HunterChunkFlags {
    boolean old(int x, int z, HunterDimension dimension);
    boolean fresh(int x, int z, HunterDimension dimension);
    boolean stored(int x, int z, HunterDimension dimension);
}
