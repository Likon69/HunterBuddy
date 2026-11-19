package com.hunterbuddy.behavior.hunter;

enum HunterTakeoffExit {
    PILLAR, STOP;

    static HunterTakeoffExit choose(boolean pillaredAlready, boolean columnFree, int spareObsidian, int blocksNeeded) {
        return !pillaredAlready && columnFree && spareObsidian >= blocksNeeded ? PILLAR : STOP;
    }
}
