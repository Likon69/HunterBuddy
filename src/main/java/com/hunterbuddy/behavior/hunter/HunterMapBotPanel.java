package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

final class HunterMapBotPanel implements HunterMapSidePanel {
    private final Supplier<HunterActivity> activity;

    HunterMapBotPanel(Supplier<HunterActivity> activity) { this.activity = activity; }

    @Override public String title() { return "Bot"; }

    @Override public String icon() { return "B"; }

    @Override public boolean visible() { return true; }

    @Override
    public List<HunterMapPanelRow> rows() {
        HunterActivity state = activity.get();
        List<HunterMapPanelRow> rows = new ArrayList<>();
        rows.add(HunterMapPanelRow.text("Action: " + state.action()));
        boolean reason = false;
        for (String line : state.lines().subList(Math.min(1, state.lines().size()), state.lines().size())) {
            boolean why = line.startsWith("Why:") || line.startsWith("Order:") || line.startsWith("Crossing waits:");
            reason |= line.startsWith("Why:");
            rows.add(HunterMapPanelRow.text(line, why ? HunterMapPanelRow.WARM : HunterMapPanelRow.TEXT));
        }
        if (!reason) rows.add(HunterMapPanelRow.text("Why: " + state.reason(), HunterMapPanelRow.WARM));
        return rows;
    }
}
