package com.hunterbuddy.behavior.hunter.map.controls;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public record HunterMapDimensionView(HunterDimension viewing, HunterDimension player) {
    public boolean editable() { return viewing != null && viewing == player; }

    public boolean selectable() { return viewing == HunterDimension.NETHER && player != null; }

    public String viewingLabel() { return label(viewing); }

    public String playerLabel() { return label(player); }

    public String overlayLabel() { return viewing == HunterDimension.NETHER ? "Overworld \u00f78 (projection)" : "Nether \u00d78 (projection)"; }

    private static String label(HunterDimension dimension) {
        if (dimension == null) return "Unknown";
        return dimension == HunterDimension.NETHER ? "Nether" : "Overworld";
    }
}
