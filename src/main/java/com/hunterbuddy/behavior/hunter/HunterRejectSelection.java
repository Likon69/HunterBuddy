package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

final class HunterRejectSelection extends Action {
    private final HunterRoute route;
    private final HunterSelectionRequest request;

    HunterRejectSelection(HunterRoute route, HunterSelectionRequest request) { super("reject-selection-order"); this.route = route; this.request = request; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        if (HunterMapOrders.peekSelection(route.runtime.world().server()) != request.order) return Success.INSTANCE;
        HunterMapOrders.takeSelection(route.runtime.world().server());
        route.selection.cancel("replaced");
        route.selection.show("selection lost: " + route.failure(ctx), false);
        route.runtime.log("SELECTION_LOST reason=" + route.failure(ctx));
        return Success.INSTANCE;
    }
}
