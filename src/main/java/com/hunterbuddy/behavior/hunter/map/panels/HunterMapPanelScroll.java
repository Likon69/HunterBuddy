package com.hunterbuddy.behavior.hunter.map.panels;

final class HunterMapPanelScroll {
    private static final int WHEEL_ROWS = 3;
    private int offset;
    private int maximum;
    private int rowPixels;

    int offset() { return offset; }

    void reset() { offset = 0; }

    void layout(int contentBottom, int limit, int rowPixels) {
        this.rowPixels = rowPixels;
        maximum = Math.max(0, contentBottom - limit);
        offset = Math.clamp(offset, 0, maximum);
    }

    void move(double vertical) { offset = Math.clamp(offset - (int) Math.round(vertical * rowPixels * WHEEL_ROWS), 0, maximum); }
}
