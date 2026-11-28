package com.hunterbuddy.behavior.hunter.map.minimap;

public final class HunterMinimapFontGrid {
    private HunterMinimapFontGrid() {}

    public static double scale(double requested) { return Math.max(1, Math.floor(requested)); }
    public static double origin(double requested, double scale) { return Math.rint(requested) - scale / 2; }
}
