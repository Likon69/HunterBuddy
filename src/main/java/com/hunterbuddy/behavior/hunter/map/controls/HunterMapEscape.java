package com.hunterbuddy.behavior.hunter.map.controls;

public enum HunterMapEscape {
    PLACEMENT, MENU, SELECTION, CLOSE;

    public record State(boolean placing, boolean menuOpen, boolean selected) {}

    public static HunterMapEscape next(State state) {
        if (state.placing()) return PLACEMENT;
        if (state.menuOpen()) return MENU;
        return state.selected() ? SELECTION : CLOSE;
    }
}
