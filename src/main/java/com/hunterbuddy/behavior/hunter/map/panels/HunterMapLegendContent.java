package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCellKind;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTerrainTile;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import java.util.ArrayList;
import java.util.List;

final class HunterMapLegendContent {
    enum Symbol { SWATCH, SECTION, RING, HIGHWAY, DOTTED }
    record Entry(String label, int color, HunterAtlasData.Marker marker, Symbol symbol) {
        Entry(String label, int color, HunterAtlasData.Marker marker) { this(label, color, marker, Symbol.SWATCH); }
    }
    private record Terrain(HunterAtlasCellKind state, String label) {}
    private static final List<Terrain> TERRAIN = List.of(new Terrain(HunterAtlasCellKind.OLD_TRAIL, "Old trail (1.12)"), new Terrain(HunterAtlasCellKind.MODERN_TRAIL, "Modern trail"),
        new Terrain(HunterAtlasCellKind.MODERN_FLOWN, "Flown"), new Terrain(HunterAtlasCellKind.MODERN_RECEIVED, "Received"), new Terrain(HunterAtlasCellKind.FRESH_OTHER, "Fresh (other)"));
    private static final List<String> CONTROLS = List.of("Click: select a trail or a non-portal marker", "Hover portals: details only; portals cannot be selected", "Ctrl+click: add/remove a branch",
        "Drag: move the map", "Right-drag: select an area", "Wheel: zoom map / scroll panels", "Esc: finish placement, close menus, clear, close map");
    private static final List<String> SHAPES = List.of("Badge: one spatial marker group", "Circle: step of the plan",
        "Arrow: the player (looking direction)", "Yellow dot: frontier", "Light ring: selected target", "Cell outline: trail under the pointer", "Number: point to look at", "Green number: automatic visit (hunter portal)");

    private HunterMapLegendContent() {}

    static List<Entry> rows() {
        List<Entry> rows = new ArrayList<>();
        rows.add(new Entry("CONTROLS", HunterMapTheme.ACCENT, null, Symbol.SECTION));
        for (String label : CONTROLS) rows.add(new Entry(label, HunterMapTheme.TEXT, null));
        rows.add(new Entry("TERRAIN", HunterMapTheme.ACCENT, null, Symbol.SECTION));
        for (Terrain terrain : TERRAIN) rows.add(new Entry(terrain.label(), HunterAtlasTerrainTile.swatch(terrain.state()), null));
        rows.add(new Entry("Observed during this line", HunterMapTheme.PLAN_REACHED, null));
        rows.add(new Entry("Still to observe", HunterMapTheme.PLAN_UNREACHED, null));
        rows.add(new Entry("Selection / preview band", HunterMapTheme.SELECTED, null));
        rows.add(new Entry("MARKERS", HunterMapTheme.ACCENT, null, Symbol.SECTION));
        for (var marker : HunterAtlasData.Marker.values()) {
            rows.add(new Entry(marker.label + (marker.used() ? " (underlined)" : "") + (marker.refused() ? " (struck)" : ""), marker.color, marker));
            if (marker == HunterAtlasData.Marker.BASE) rows.add(new Entry(HunterAtlasData.Mark.STASH_LABEL, HunterAtlasData.Mark.STASH_COLOR, marker));
        }
        rows.add(new Entry("GROUP BADGES", HunterMapTheme.ACCENT, null, Symbol.SECTION));
        rows.add(new Entry("I3: 3 candidates", HunterAtlasData.Marker.CANDIDATE.color, null));
        rows.add(new Entry("S3: 3 detected stashes", HunterAtlasData.Mark.STASH_COLOR, null));
        rows.add(new Entry("B3: 3 detected bases", HunterAtlasData.Marker.BASE.color, null));
        rows.add(new Entry("B1+: 1 base and other markers", HunterAtlasData.Marker.BASE.color, null));
        rows.add(new Entry("S2+: 2 stashes and other markers", HunterAtlasData.Mark.STASH_COLOR, null));
        rows.add(new Entry("Priority: bases, stashes, then majority", HunterMapTheme.TEXT, null));
        rows.add(new Entry("Count: displayed family; +: extra members", HunterMapTheme.TEXT, null));
        rows.add(new Entry("Above 99: 99+ with one +; hover for exact counts", HunterMapTheme.TEXT, null));
        rows.add(new Entry("LINES AND SYMBOLS", HunterMapTheme.ACCENT, null, Symbol.SECTION));
        rows.add(new Entry("Projected player: ring in the other dimension", HunterMapTheme.OVERLAY, null, Symbol.RING));
        rows.add(new Entry("Highways: grey lines", HunterMapTheme.TEXT_DIM, null, Symbol.HIGHWAY));
        rows.add(new Entry("Overlay: dotted trails from the other dimension", HunterMapTheme.OVERLAY, null, Symbol.DOTTED));
        for (var role : HunterAtlasData.Role.values()) rows.add(new Entry("Line: " + role.label, HunterMapTheme.TEXT_DIM, null));
        for (String label : SHAPES) rows.add(new Entry(label, HunterMapTheme.TEXT_DIM, null));
        return List.copyOf(rows);
    }
}
