package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public final class HunterMapBotPanel implements HunterMapSidePanel {
    private enum DetailView { COLLAPSED, EXPANDED }
    public record Controls(Supplier<HunterBotStatus> status, BooleanSupplier orderActive, Runnable cancel) {}

    private final Supplier<HunterActivity> activity;
    private final Controls controls;
    private DetailView details = DetailView.COLLAPSED;

    public HunterMapBotPanel(Supplier<HunterActivity> activity, Controls controls) {
        this.activity = activity;
        this.controls = controls;
    }

    @Override public String title() { return "BOT"; }

    @Override public String icon() { return "B"; }

    @Override public boolean visible() { return true; }

    @Override
    public List<HunterMapPanelRow> rows() {
        HunterActivity state = activity.get();
        List<HunterMapPanelRow> rows = new ArrayList<>();
        rows.add(HunterMapPanelRow.text("CURRENT ACTIVITY", HunterMapPanelRow.DIM));
        HunterBotStatus status = controls.status().get();
        String activity = switch (status) {
            case OFF -> "Stopped";
            case PAUSED -> "Paused";
            case LANDING -> "Landing…";
            case RUNNING -> state.action();
        };
        rows.add(HunterMapPanelRow.heading(activity));
        if (status == HunterBotStatus.PAUSED) rows.add(HunterMapPanelRow.text("You have control", HunterMapPanelRow.DIM));
        if (state.goal() != null) rows.add(HunterMapPanelRow.pair("Target", state.goal().label(), HunterMapPanelRow.TEXT));
        if (state.knownReason()) rows.add(HunterMapPanelRow.text(CoordinateCensor.apply(state.reason()), HunterMapPanelRow.WARM));
        addDetails(rows, state);
        if (controls.orderActive().getAsBoolean()) rows.add(HunterMapPanelRow.button("Cancel order", controls.cancel(), HunterMapButtonStyle.SECONDARY));
        return List.copyOf(rows);
    }

    private void addDetails(List<HunterMapPanelRow> rows, HunterActivity state) {
        HunterActivity.Detail detail = state.detail();
        if (detail.hasCrossingWait()) {
            rows.add(HunterMapPanelRow.separator());
            rows.add(HunterMapPanelRow.pair("Crossing waits", detail.crossingWait(), HunterMapPanelRow.WARM));
        }
        addSecondary(rows, state.lines().subList(Math.min(1, state.lines().size()), state.lines().size()));
    }

    private void addSecondary(List<HunterMapPanelRow> rows, List<String> secondary) {
        if (secondary.isEmpty()) return;
        rows.add(HunterMapPanelRow.link(details == DetailView.EXPANDED ? "Details v" : "More details >", HunterMapPanelRow.DIM, this::toggleDetails));
        if (details == DetailView.EXPANDED) secondary.forEach(line -> rows.add(HunterMapPanelRow.text(CoordinateCensor.apply(line), HunterMapPanelRow.DIM)));
    }

    private void toggleDetails() { details = details == DetailView.EXPANDED ? DetailView.COLLAPSED : DetailView.EXPANDED; }
}
