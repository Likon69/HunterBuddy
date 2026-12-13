package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotStatus;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public final class HunterMapBotPanel implements HunterMapSidePanel {
    public record Controls(Supplier<HunterBotStatus> status, BooleanSupplier orderActive, Runnable cancel) {}

    private final Supplier<HunterActivity> activity;
    private final Controls controls;
    private final Supplier<String> orderSummary;

    public HunterMapBotPanel(Supplier<HunterActivity> activity, Controls controls, Supplier<String> orderSummary) {
        this.activity = activity;
        this.controls = controls;
        this.orderSummary = orderSummary;
    }

    @Override public String title() { return "BOT"; }

    @Override public String icon() { return "B"; }

    @Override public boolean visible() { return true; }

    @Override
    public List<HunterMapPanelRow> rows() {
        return List.of(HunterMapPanelRow.heading(activityLabel()), cancelButton(),
            HunterMapPanelRow.text(orderSummary.get(), HunterMapPanelRow.DIM));
    }

    private String activityLabel() {
        return switch (controls.status().get()) {
            case OFF -> "Stopped";
            case PAUSED -> "Paused";
            case LANDING -> "Landing…";
            case RUNNING -> activity.get().action();
        };
    }

    private HunterMapPanelRow cancelButton() {
        if (!controls.orderActive().getAsBoolean()) return HunterMapPanelRow.disabled("Cancel order");
        return HunterMapPanelRow.button("Cancel order", this::cancel, HunterMapButtonStyle.SECONDARY);
    }

    private void cancel() {
        if (controls.orderActive().getAsBoolean()) controls.cancel().run();
    }
}
