package com.hunterbuddy.behavior.hunter.map.panels;

import java.util.ArrayList;
import java.util.List;

final class HunterMapPanelInline {
    static List<HunterMapPanelCard.Row> place(HunterMapPanelRow.Controls controls, HunterMapPanelCard.Bounds bounds, HunterPanelRowLayout.Layout layout) {
        List<HunterMapPanelCard.Row> placed = new ArrayList<>();
        for (int index = 0; index < controls.buttons().size(); index++) {
            var box = layout.boxes().get(index);
            placed.add(new HunterMapPanelCard.Row(controls.buttons().get(index), new HunterMapPanelCard.Bounds(bounds.x() + box.x(), bounds.y() + box.y(), box.width(), box.height())));
        }
        return placed;
    }

    private HunterMapPanelInline() {}
}
