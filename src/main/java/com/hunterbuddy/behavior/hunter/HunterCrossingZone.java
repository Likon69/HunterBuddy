package com.hunterbuddy.behavior.hunter;

final class HunterCrossingZone {
    static final int NETHER_PORTAL_LIMIT_BLOCKS = 3_749_998;

    enum Mode { NETHER_SIGNS, OVERWORLD_TRAIL_END, DEEP_NETHER }

    private HunterCrossingZone() {}

    static Mode mode(HunterDimension dimension, int blockX, int blockZ) {
        if (dimension == HunterDimension.OVERWORLD) return Mode.OVERWORLD_TRAIL_END;
        return beyondLimit(blockX) || beyondLimit(blockZ) ? Mode.DEEP_NETHER : Mode.NETHER_SIGNS;
    }

    private static boolean beyondLimit(int block) {
        return Math.abs((long) block) > NETHER_PORTAL_LIMIT_BLOCKS;
    }
}
