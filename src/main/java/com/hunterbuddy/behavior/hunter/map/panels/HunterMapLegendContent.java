package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCellKind;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTerrainTile;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapTrailLegend;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapLayers;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class HunterMapLegendContent {
    enum Symbol { SWATCH, SECTION, RING, HIGHWAY, DOTTED }
    record Entry(String label, int color, HunterAtlasData.Marker marker, Symbol symbol) {
        Entry(String label, int color, HunterAtlasData.Marker marker) { this(label, color, marker, Symbol.SWATCH); }
    }
    private static final List<String> MOUSE = List.of("Click: select a trail or a marker; Ctrl+click: add or remove a branch", "Drag: move the map; wheel: zoom, or scroll a panel",
        "Right-drag: select the branches in an area", "Esc: end placement, close a menu, clear the selection, close the map");
    private static final List<String> ORDERS = List.of("Start / Stop, Pause / Resume, Land & Stop: control the bot; Cancel order: drops the order",
        "Follow selection, Cross and follow selection (click twice): fly the selected branches",
        "Selected cell: Fly here, Cross here and look (click twice), Copy coordinates; selected exit: Follow from this exit, Forget this point",
        "Add a look point: then click the band to place numbered points", "Map data: Forget visible, Forget explored (click twice); other dimension: READ ONLY",
        "Minimap (HUD): size, zoom and rotate settings; zoom keys in the module settings");

    private HunterMapLegendContent() {}

    private static Entry section(String title) { return new Entry(title, HunterMapTheme.ACCENT, null, Symbol.SECTION); }

    private static Entry text(String label) { return new Entry(label, HunterMapTheme.TEXT, null, Symbol.SECTION); }

    private static String roleLabel(HunterAtlasData.Role role) {
        return switch (role) {
            case ROUTE -> HunterAtlasData.Role.ROUTE.label + " / " + HunterAtlasData.Role.TRANSIT.label.toLowerCase(Locale.ROOT);
            case RETURN -> "Return line and square";
            default -> role.label;
        };
    }

    static List<Entry> rows() {
        List<Entry> rows = new ArrayList<>();
        rows.add(section("MOUSE"));
        MOUSE.forEach(label -> rows.add(text(label)));
        rows.add(section("TRAILS AND VEIL"));
        rows.add(new Entry(HunterMapTrailLegend.OLD, HunterAtlasTerrainTile.swatch(HunterAtlasCellKind.OLD_TRAIL), null));
        rows.add(new Entry(HunterMapTrailLegend.MODERN + " (also when flown)", HunterAtlasTerrainTile.swatch(HunterAtlasCellKind.MODERN_TRAIL), null));
        rows.add(new Entry("Flown route (Layers: " + HunterMapLayers.Layer.HISTORY.label + ")", HunterMapTheme.FLOWN_TRACE, null));
        rows.add(new Entry("Selected branches and preview band", HunterMapTheme.SELECTED, null));
        rows.add(new Entry("Observed during this line", HunterMapTheme.PLAN_REACHED, null));
        rows.add(new Entry("Still to observe", HunterMapTheme.PLAN_UNREACHED, null));
        for (var role : HunterAtlasData.Role.values()) if (role != HunterAtlasData.Role.TRANSIT) rows.add(new Entry("Line: " + roleLabel(role), role.color, null));
        rows.add(new Entry("Highways: grey lines", HunterAtlasCanvas.HIGHWAY_COLOR, null, Symbol.HIGHWAY));
        rows.add(new Entry("Overlay: dotted trails of the other dimension", HunterMapTheme.OVERLAY, null, Symbol.DOTTED));
        rows.add(new Entry("Projected player: ring in the other dimension", HunterMapTheme.OVERLAY, null, Symbol.RING));
        rows.add(section("MARKERS"));
        for (var marker : HunterAtlasData.Marker.values()) {
            if (marker.refused() || marker == HunterAtlasData.Marker.JUNCTION) continue;
            rows.add(new Entry(marker.label + (marker.used() ? " (underlined)" : ""), marker.color, marker));
            if (marker == HunterAtlasData.Marker.BASE) rows.add(new Entry(HunterAtlasData.Mark.STASH_LABEL, HunterAtlasData.Mark.STASH_COLOR, marker));
        }
        rows.add(new Entry("Refused portal (struck)", HunterAtlasData.Marker.REFUSED_PORTAL.color, HunterAtlasData.Marker.REFUSED_PORTAL));
        rows.add(new Entry("Look point you added (number)", HunterMapTheme.VISIT, null));
        rows.add(new Entry("Automatic visit at a hunter portal (number)", HunterMapTheme.VISIT_AUTOMATIC, null));
        rows.add(text("Badge, e.g. I3: a group of 3 nearby markers; hover for details"));
        rows.add(section("BOT AND ORDERS"));
        ORDERS.forEach(label -> rows.add(text(label)));
        return List.copyOf(rows);
    }
}
