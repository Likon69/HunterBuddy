package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

final class HunterCancelSelection extends Action {
    private final HunterRoute route;
    private final String reason;

    HunterCancelSelection(HunterRoute route) { this(route, null); }
    HunterCancelSelection(HunterRoute route, String reason) { super("cancel-selection"); this.route = route; this.reason = reason; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        route.selection.cancel(reason != null ? reason : HunterMapOrders.cancelPending(route.runtime.world().server()) ? "cancelled"
            : route.request() != null && route.request().active() ? "replaced by branch request" : "replaced by map order");
        return Success.INSTANCE;
    }
}
