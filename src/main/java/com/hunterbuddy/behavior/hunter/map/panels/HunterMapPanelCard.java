package com.hunterbuddy.behavior.hunter.map.panels;

import java.util.List;

record HunterMapPanelCard(int index, HunterMapPanelContents.Snapshot panel, Bounds bounds, Presentation presentation, List<Row> rows) {
    enum Presentation { ICON, OPEN, CLOSED }

    record Bounds(int x, int y, int width, int height) {
        boolean contains(double px, double py) { return px >= x && px < x + width && py >= y && py < y + height; }
        Bounds shifted(int dy) { return new Bounds(x, y + dy, width, height); }
    }

    record Row(HunterMapPanelRow content, Bounds bounds) {}

    HunterMapPanelCard shifted(int dy) {
        return new HunterMapPanelCard(index, panel, bounds.shifted(dy), presentation,
            rows.stream().map(row -> new Row(row.content(), row.bounds().shifted(dy))).toList());
    }
}
