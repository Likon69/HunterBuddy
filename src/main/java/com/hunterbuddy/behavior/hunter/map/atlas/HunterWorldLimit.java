package com.hunterbuddy.behavior.hunter.map.atlas;

import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;

public final class HunterWorldLimit {
    public static final int CHUNKS = SectionPos.blockToSectionCoord(Level.MAX_LEVEL_SIZE);

    private HunterWorldLimit() {}

    public static double fittingScale(double areaPixels) { return areaPixels / (2.0 * CHUNKS); }
}
