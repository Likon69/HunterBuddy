package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotPause;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class HunterMapBotPanel implements HunterMapSidePanel {
    private final Supplier<HunterActivity> activity;

    public HunterMapBotPanel(Supplier<HunterActivity> activity) { this.activity = activity; }

    @Override public String title() { return "Bot"; }

    @Override public String icon() { return "B"; }

    @Override public boolean visible() { return true; }

    @Override
    public List<HunterMapPanelRow> rows() {
        HunterActivity state = activity.get();
        List<HunterMapPanelRow> rows = new ArrayList<>();
        if (HunterBotPause.paused()) {
            rows.add(HunterMapPanelRow.text("Action: paused by user (you have control)"));
            rows.add(HunterMapPanelRow.text("Why: paused by user (you have control)", HunterMapPanelRow.WARM));
            return rows;
        }
        rows.add(HunterMapPanelRow.text("Action: " + state.action()));
        boolean reason = false;
        for (String line : state.lines().subList(Math.min(1, state.lines().size()), state.lines().size())) {
            boolean why = line.startsWith("Why:") || line.startsWith("Order:") || line.startsWith("Crossing waits:");
            reason |= line.startsWith("Why:");
            rows.add(HunterMapPanelRow.text(CoordinateCensor.apply(line), why ? HunterMapPanelRow.WARM : HunterMapPanelRow.TEXT));
        }
        if (!reason && state.knownReason()) rows.add(HunterMapPanelRow.text("Why: " + state.reason(), HunterMapPanelRow.WARM));
        return rows;
    }
}
