package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.route.orders.HunterOrderState;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class HunterMapOrderPanel implements HunterMapSidePanel {
    private final Supplier<HunterActivity> activity;
    private final Supplier<String> lastOrder;

    public HunterMapOrderPanel(Supplier<HunterActivity> activity, Supplier<String> lastOrder) {
        this.activity = activity;
        this.lastOrder = lastOrder;
    }

    @Override public String title() { return "ORDER DETAILS"; }

    @Override public String icon() { return "O"; }

    @Override public boolean initiallyExpanded() { return false; }

    @Override public boolean visible() {
        HunterActivity.Detail detail = activity.get().detail();
        return detail.hasOrder() || hasReason(detail);
    }

    @Override public int stripe() { return refused() ? HunterMapTheme.ORDER_STRIPE : HunterMapTheme.TRAIL_LINE; }

    private boolean refused() { return activity.get().detail().orderState() == HunterOrderState.REFUSED; }

    static String stateLabel(HunterOrderState state) {
        String name = state.label();
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    public String summary() {
        String latest = lastOrder.get();
        if (latest != null) return latest;
        HunterActivity.Detail detail = activity.get().detail();
        if (detail.hasOrder()) return detail.order();
        return detail.orderState() == null ? "No active order" : stateLabel(detail.orderState());
    }

    @Override
    public List<HunterMapPanelRow> rows() {
        HunterActivity.Detail detail = activity.get().detail();
        List<HunterMapPanelRow> rows = new ArrayList<>();
        if (detail.hasOrder()) rows.add(HunterMapPanelRow.text(detail.order(), HunterMapPanelRow.DIM));
        if (hasReason(detail)) rows.add(HunterMapPanelRow.text(detail.orderReason(), HunterMapPanelRow.WARM));
        return List.copyOf(rows);
    }

    private static boolean hasReason(HunterActivity.Detail detail) {
        return detail.orderReason() != null && !detail.orderReason().isBlank();
    }
}
