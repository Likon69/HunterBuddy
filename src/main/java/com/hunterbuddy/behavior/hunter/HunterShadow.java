package com.hunterbuddy.behavior.hunter;

public record HunterShadow(HunterDimension dimension, double x, double z, int minChunkX,
                           int minChunkZ, int maxChunkX, int maxChunkZ, String linkedNode,
                           HunterWindow window, boolean weak, String exactMatch) {
    public HunterShadow {
        exactMatch = exactMatch == null ? "" : exactMatch;
    }
}
