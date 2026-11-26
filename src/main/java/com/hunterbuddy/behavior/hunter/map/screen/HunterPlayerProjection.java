package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;

public final class HunterPlayerProjection {
    private HunterPlayerProjection() {}

    public static HunterGroundPoint onMapOf(HunterDimension shown, HunterDimension player, double blockX, double blockZ) {
        if (shown == null || player == null) return null;
        double x = blockX / HunterMapViewport.BLOCKS_PER_CHUNK, z = blockZ / HunterMapViewport.BLOCKS_PER_CHUNK;
        return shown == player ? new HunterGroundPoint(x, z) : new HunterGroundPoint(player.project(x), player.project(z));
    }
}
