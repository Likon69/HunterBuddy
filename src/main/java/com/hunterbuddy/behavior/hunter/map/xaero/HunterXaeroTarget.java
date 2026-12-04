package com.hunterbuddy.behavior.hunter.map.xaero;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;

public record HunterXaeroTarget(HunterDimension dimension, int blockX, int blockZ) {
    static final int BLOCKS_PER_CHUNK = 16;

    public static HunterXaeroTarget of(HunterGroundPoint centerInChunks, HunterDimension displayed) {
        return new HunterXaeroTarget(displayed, (int) Math.floor(centerInChunks.x() * BLOCKS_PER_CHUNK), (int) Math.floor(centerInChunks.z() * BLOCKS_PER_CHUNK));
    }

    public String viewedKey(HunterDimension player) { return dimension == player ? null : dimension.key(); }
}
