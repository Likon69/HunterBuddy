package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.route.orders.HunterOrderState;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class HunterMapOrderPanel implements HunterMapSidePanel {
    private enum View { COLLAPSED, EXPANDED }

    private final Supplier<HunterActivity> activity;
    private final Supplier<String> lastOrder;
    private View view = View.COLLAPSED;

    public HunterMapOrderPanel(Supplier<HunterActivity> activity, Supplier<String> lastOrder) {
        this.activity = activity;
        this.lastOrder = lastOrder;
    }

    @Override public String title() { return "LAST ORDER"; }

    @Override public String icon() { return "O"; }

    @Override public boolean visible() { return activity.get().detail().hasOrder() || lastOrder.get() != null; }

    @Override public int stripe() { return refused() ? HunterMapTheme.ORDER_STRIPE : HunterMapTheme.TRAIL_LINE; }

    private boolean refused() { return activity.get().detail().orderState() == HunterOrderState.REFUSED; }

    static String stateLabel(HunterOrderState state) {
        String name = state.label();
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    @Override
    public List<HunterMapPanelRow> rows() {
        HunterActivity.Detail detail = activity.get().detail();
        List<HunterMapPanelRow> rows = new ArrayList<>();
        String heading = detail.orderState() == null ? detail.hasOrder() ? detail.order() : lastOrder.get() : stateLabel(detail.orderState());
        rows.add(HunterMapPanelRow.text(CoordinateCensor.apply(heading), refused() ? HunterMapPanelRow.WARM : HunterMapPanelRow.TEXT));
        rows.add(HunterMapPanelRow.link(view == View.EXPANDED ? "Details v" : "Details >", HunterMapPanelRow.DIM, this::toggle));
        if (view == View.EXPANDED) {
            if (detail.hasOrder()) rows.add(HunterMapPanelRow.text(CoordinateCensor.apply(detail.order()), HunterMapPanelRow.DIM));
            if (detail.orderReason() != null && !detail.orderReason().isBlank()) rows.add(HunterMapPanelRow.text(CoordinateCensor.apply(detail.orderReason()), HunterMapPanelRow.WARM));
        }
        return List.copyOf(rows);
    }

    private void toggle() { view = view == View.EXPANDED ? View.COLLAPSED : View.EXPANDED; }
}
