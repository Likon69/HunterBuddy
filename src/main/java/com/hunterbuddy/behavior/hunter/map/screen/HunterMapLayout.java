package com.hunterbuddy.behavior.hunter.map.screen;

public final class HunterMapLayout {
    public static final int TOP = 38;
    public static final int MARGIN = 8;
    private HunterMapLayout() {}
    static int bottom(int fontHeight) { return MARGIN * 2 + fontHeight * 5; }
}
