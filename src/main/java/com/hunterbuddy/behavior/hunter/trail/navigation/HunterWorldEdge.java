package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public final class HunterWorldEdge {
    private static final int OVERWORLD_BLOCKS = 30_000_000;
    private static final int NETHER_BLOCKS = OVERWORLD_BLOCKS / 8;

    private HunterWorldEdge() {}

    public static int blocks(HunterDimension dimension) { return dimension == HunterDimension.NETHER ? NETHER_BLOCKS : OVERWORLD_BLOCKS; }
}
