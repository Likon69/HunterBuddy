package com.hunterbuddy.behavior.hunter;

final class HunterMapLayout {
    static final int TOP = 38;
    static final int MARGIN = 8;
    private HunterMapLayout() {}
    static int bottom(int fontHeight) { return MARGIN * 2 + fontHeight * 5; }
}
