package com.hunterbuddy.behavior.hunter.map.scale;

public final class HunterFontGrid {
    private static final double SMALLEST = 1;
    private static final double GLYPH_HEIGHT = 9;
    private static final double TEXT_RATIO = 1.6;

    private HunterFontGrid() {}

    public static double physical(double requested) { return Math.max(SMALLEST, Math.round(requested * TEXT_RATIO)); }

    public static double fitting(double requested) { return Math.max(SMALLEST, Math.floor(requested)); }

    public static double nearest(double requested, double lineHeight) {
        return Math.max(SMALLEST, Math.min(Math.floor(requested + 0.5), Math.floor(lineHeight / GLYPH_HEIGHT)));
    }
}
