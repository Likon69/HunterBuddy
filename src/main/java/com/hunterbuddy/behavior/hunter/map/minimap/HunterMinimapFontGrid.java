package com.hunterbuddy.behavior.hunter.map.minimap;

import com.hunterbuddy.behavior.hunter.map.scale.HunterFontGrid;

public final class HunterMinimapFontGrid {
    private HunterMinimapFontGrid() {}

    public static double scale(double requested) { return HunterFontGrid.nearest(requested, Double.MAX_VALUE); }
    public static double scale(double requested, double lineHeight) { return HunterFontGrid.nearest(requested, lineHeight); }
    public static double origin(double requested, double scale) { return Math.rint(requested) - scale / 2; }
}
