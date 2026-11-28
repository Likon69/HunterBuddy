package com.hunterbuddy.behavior.hunter.map.panels;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

final class HunterMapPanelInline {
    private static final int PADDING = HunterMapPanelPainter.PADDING;
    private static final int GAP = 4;

    static List<HunterMapPanelCard.Row> place(HunterMapPanelRow.Controls controls, HunterMapPanelCard.Bounds bounds, ToIntFunction<String> measure) {
        List<HunterMapPanelCard.Row> placed = new ArrayList<>();
        int right = bounds.x() + bounds.width();
        for (int i = controls.buttons().size() - 1; i >= 0; i--) {
            var button = controls.buttons().get(i);
            int width = measure.applyAsInt(button.text()) + PADDING * 2;
            right -= width;
            placed.addFirst(new HunterMapPanelCard.Row(button, new HunterMapPanelCard.Bounds(right, bounds.y(), width, bounds.height())));
            right -= GAP;
        }
        return placed;
    }

    private HunterMapPanelInline() {}
}
