package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;

final class HunterCancelSelection extends Action {
    private final HunterRoute route;
    private final String reason;

    HunterCancelSelection(HunterRoute route) { this(route, null); }
    HunterCancelSelection(HunterRoute route, String reason) { super("cancel-selection"); this.route = route; this.reason = reason; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        route.selection().cancel(reason != null ? reason : HunterMapOrders.cancelPending(route.runtime().world().server()) ? "cancelled"
            : route.requests().request() != null && route.requests().request().active() ? "replaced by branch request" : "replaced by map order");
        return Success.INSTANCE;
    }
}
