package com.hunterbuddy.behavior.hunter.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCellKind;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;

final class HunterMcpMapLegend {
    private HunterMcpMapLegend() {}

    static JsonArray entries() {
        JsonArray legend = new JsonArray();
        add(legend, "Old (1.12) trail, flown or not", HunterAtlasCellKind.OLD_TRAIL.color());
        add(legend, "Old trail, received but not a trail core", HunterAtlasCellKind.OLD_RECEIVED.color());
        add(legend, "Modern trail", HunterAtlasCellKind.MODERN_TRAIL.color());
        add(legend, "Modern trail, received", HunterAtlasCellKind.MODERN_RECEIVED.color());
        add(legend, "Known terrain", HunterAtlasCellKind.KNOWN.color());
        add(legend, "Flown route", HunterMapTheme.FLOWN_TRACE);
        add(legend, "Selected branches", HunterMapTheme.SELECTED);
        for (HunterAtlasData.Role role : HunterAtlasData.Role.values()) add(legend, "Line: " + role.label, role.color);
        add(legend, "Highway", HunterAtlasCanvas.HIGHWAY_COLOR);
        for (HunterAtlasData.Marker marker : HunterAtlasData.Marker.values()) {
            if (!marker.refused() && marker != HunterAtlasData.Marker.JUNCTION) add(legend, "Marker: " + marker.label, marker.color);
        }
        add(legend, "Bot arrow", HunterMapTheme.PLAYER_FILL);
        add(legend, "Current goal ring", HunterMapTheme.GOAL_RING);
        return legend;
    }

    private static void add(JsonArray legend, String meaning, int color) {
        JsonObject entry = new JsonObject();
        entry.addProperty("meaning", meaning);
        entry.addProperty("color", String.format("#%06x", color & 0xffffff));
        if (color >>> 24 != 255) entry.addProperty("alpha", color >>> 24);
        legend.add(entry);
    }
}
