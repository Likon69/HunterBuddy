package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterWindow;

public record HunterShadow(HunterDimension dimension, double x, double z, int minChunkX,
                           int minChunkZ, int maxChunkX, int maxChunkZ, String linkedNode,
                           HunterWindow window, boolean weak, String exactMatch) {
    public HunterShadow {
        exactMatch = exactMatch == null ? "" : exactMatch;
    }
}
