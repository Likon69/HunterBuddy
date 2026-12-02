package com.hunterbuddy.behavior.hunter.map.badges;

public enum HunterGroupClickDecision {
    NOTHING(""), ZOOM("\nClick to zoom in"), PANEL("\nClick to list markers");

    private final String hint;

    HunterGroupClickDecision(String hint) { this.hint = hint; }

    public String hint() { return hint; }

    public static HunterGroupClickDecision of(HunterAtlasBadge badge, boolean zoomSeparates) {
        if (badge == null || badge.kind() == HunterAtlasBadge.Kind.SINGLE) return NOTHING;
        return zoomSeparates ? ZOOM : PANEL;
    }
}
