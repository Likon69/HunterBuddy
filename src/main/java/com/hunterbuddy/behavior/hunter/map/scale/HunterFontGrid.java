package com.hunterbuddy.behavior.hunter.map.scale;

public final class HunterFontGrid {
    private static final double SMALLEST = 1;
    private static final double EVEN_STEP = 2;
    private static final double GLYPH_HEIGHT = 9;

    private HunterFontGrid() {}

    public static double physical(double requested) { return atLeast(requested); }

    public static double atLeast(double requested) {
        return requested <= SMALLEST ? SMALLEST : EVEN_STEP * Math.ceil(requested / EVEN_STEP);
    }

    public static double fitting(double requested) {
        return requested < EVEN_STEP ? SMALLEST : EVEN_STEP * Math.floor(requested / EVEN_STEP);
    }

    public static double nearest(double requested, double lineHeight) {
        return Math.max(SMALLEST, Math.min(Math.floor(requested + 0.5), Math.floor(lineHeight / GLYPH_HEIGHT)));
    }
}
