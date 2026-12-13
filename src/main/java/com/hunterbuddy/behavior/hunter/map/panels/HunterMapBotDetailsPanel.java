package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class HunterMapBotDetailsPanel implements HunterMapSidePanel {
    private final Supplier<HunterActivity> activity;
    private final Supplier<HunterBotStatus> status;

    public HunterMapBotDetailsPanel(Supplier<HunterActivity> activity, Supplier<HunterBotStatus> status) {
        this.activity = activity;
        this.status = status;
    }

    @Override public String title() { return "BOT DETAILS"; }
    @Override public String icon() { return "D"; }
    @Override public boolean initiallyExpanded() { return false; }

    @Override public boolean visible() {
        HunterActivity state = activity.get();
        return status.get() == HunterBotStatus.PAUSED || state.goal() != null || state.knownReason()
            || state.detail().hasCrossingWait() || state.lines().size() > 1;
    }

    @Override public List<HunterMapPanelRow> rows() {
        HunterActivity state = activity.get();
        List<HunterMapPanelRow> rows = new ArrayList<>();
        if (status.get() == HunterBotStatus.PAUSED) rows.add(HunterMapPanelRow.text("You have control", HunterMapPanelRow.DIM));
        if (state.goal() != null) rows.add(HunterMapPanelRow.pair("Target", state.goal().label(), HunterMapPanelRow.TEXT));
        if (state.knownReason()) rows.add(HunterMapPanelRow.text(state.reason(), HunterMapPanelRow.WARM));
        if (state.detail().hasCrossingWait()) rows.add(HunterMapPanelRow.pair("Crossing waits", state.detail().crossingWait(), HunterMapPanelRow.WARM));
        state.lines().stream().skip(1).forEach(line -> rows.add(HunterMapPanelRow.text(line, HunterMapPanelRow.DIM)));
        return List.copyOf(rows);
    }
}
