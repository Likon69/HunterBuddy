package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public final class HunterCrossingZone {
    static final int NETHER_PORTAL_LIMIT_BLOCKS = 3_749_998;

    public enum Mode { NETHER_SIGNS, OVERWORLD_TRAIL_END, DEEP_NETHER }

    private HunterCrossingZone() {}

    public static Mode mode(HunterDimension dimension, int blockX, int blockZ) {
        if (dimension == HunterDimension.OVERWORLD) return Mode.OVERWORLD_TRAIL_END;
        return beyondLimit(blockX) || beyondLimit(blockZ) ? Mode.DEEP_NETHER : Mode.NETHER_SIGNS;
    }

    private static boolean beyondLimit(int block) {
        return Math.abs((long) block) > NETHER_PORTAL_LIMIT_BLOCKS;
    }
}
