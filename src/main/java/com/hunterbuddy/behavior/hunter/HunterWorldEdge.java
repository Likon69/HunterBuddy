package com.hunterbuddy.behavior.hunter;

final class HunterWorldEdge {
    private static final int OVERWORLD_BLOCKS = 30_000_000;
    private static final int NETHER_BLOCKS = OVERWORLD_BLOCKS / 8;

    private HunterWorldEdge() {}

    static int blocks(HunterDimension dimension) { return dimension == HunterDimension.NETHER ? NETHER_BLOCKS : OVERWORLD_BLOCKS; }
}
