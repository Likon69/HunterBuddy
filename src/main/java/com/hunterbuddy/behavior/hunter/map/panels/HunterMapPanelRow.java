package com.hunterbuddy.behavior.hunter.map.panels;

record HunterMapPanelRow(String text, int color, boolean button, Runnable action) {
    static final int TEXT = 0xffdbe6ff;
    static final int DIM = 0xff7f8fb0;
    static final int WARM = 0xffffd24a;

    static HunterMapPanelRow text(String text) { return new HunterMapPanelRow(text, TEXT, false, null); }
    static HunterMapPanelRow text(String text, int color) { return new HunterMapPanelRow(text, color, false, null); }
    static HunterMapPanelRow link(String text, int color, Runnable action) { return new HunterMapPanelRow(text, color, false, action); }
    static HunterMapPanelRow button(String text, Runnable action) { return new HunterMapPanelRow(text, TEXT, true, action); }
    static HunterMapPanelRow disabled(String text) { return new HunterMapPanelRow(text, DIM, true, null); }
}
