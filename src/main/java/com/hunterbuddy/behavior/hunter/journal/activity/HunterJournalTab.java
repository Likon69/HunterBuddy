package com.hunterbuddy.behavior.hunter.journal.activity;

import meteordevelopment.meteorclient.utils.render.color.Color;

public enum HunterJournalTab {
    INFO("Info", new Color(235, 240, 248)),
    FLIGHT("Flight", new Color(110, 190, 255)),
    ROUTE("Route", new Color(120, 220, 140)),
    REGEAR("Regear", new Color(255, 170, 60)),
    PORTAL("Portal", new Color(190, 140, 255)),
    FOUND("Found", new Color(255, 225, 90)),
    ERRORS("End/Errors", new Color(255, 100, 100)),
    PERCEPTION("Perception", new Color(150, 170, 195));

    private final String label;
    private final Color color;

    HunterJournalTab(String label, Color color) {
        this.label = label;
        this.color = color;
    }

    public String label() { return label; }
    public Color color() { return color; }

    @Override
    public String toString() { return label; }

    public static HunterJournalTab of(String text) {
        String key = keyword(text);
        if (key.startsWith("END") || key.equals("STOP") || key.equals("PILOT_TREE_STOP") || key.startsWith("PILOT_STATE_")
            || key.contains("REFUS") || key.contains("FAILED")) return ERRORS;
        if (startsWithAny(key, "NATIVE_", "FLIGHT", "LANDING", "TAKEOFF")) return FLIGHT;
        if (key.equals("FOLLOW") || startsWithAny(key, "ROUTE_", "BRANCH_", "FRONTIER_", "ANCHOR_", "SKIP_",
            "STOP_POINT", "INSPECT", "CROSSING_", "SIGNAL_DECISION", "SIGNAL_STOP_RETAINED", "SIGNAL_LEARNED")) return ROUTE;
        if (key.startsWith("REGEAR_")) return REGEAR;
        if (startsWithAny(key, "PORTAL_", "CHECK", "PASSAGE")) return PORTAL;
        if (key.startsWith("FOUND")) return FOUND;
        return PERCEPTION;
    }

    private static String keyword(String text) {
        int end = 0;
        while (end < text.length()) {
            char c = text.charAt(end);
            if (c == ' ' || c == '=' || c == ':') break;
            end++;
        }
        return text.substring(0, end);
    }

    private static boolean startsWithAny(String key, String... prefixes) {
        for (String prefix : prefixes) if (key.startsWith(prefix)) return true;
        return false;
    }
}
