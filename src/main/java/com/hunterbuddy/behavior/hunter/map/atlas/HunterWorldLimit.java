package com.hunterbuddy.behavior.hunter.map.atlas;

import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.World;

public final class HunterWorldLimit {
    public static final int CHUNKS = ChunkSectionPos.getSectionCoord(World.HORIZONTAL_LIMIT);

    private HunterWorldLimit() {}

    public static double fittingScale(double areaPixels) { return areaPixels / (2.0 * CHUNKS); }
}
