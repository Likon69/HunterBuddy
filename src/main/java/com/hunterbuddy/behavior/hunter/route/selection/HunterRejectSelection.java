package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotPause;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;

final class HunterRejectSelection extends Action {
    private final HunterRoute route;
    private final HunterSelectionRequest request;

    HunterRejectSelection(HunterRoute route, HunterSelectionRequest request) { super("reject-selection-order"); this.route = route; this.request = request; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        if (HunterMapOrders.peekSelection(route.runtime().world().server()) != request.order()) return Success.INSTANCE;
        HunterMapOrders.takeSelection(route.runtime().world().server());
        route.selection().cancel("replaced");
        route.selection().showRefused("selection lost: " + route.runState().failure(ctx));
        route.runtime().log("SELECTION_LOST reason=" + route.runState().failure(ctx));
        if (!ctx.sensors().gliding()) {
            HunterBotPause.pauseAfterOrder();
            route.runtime().log("SELECTION_REFUSED_PAUSED reason=" + route.runState().failure(ctx));
        }
        return Success.INSTANCE;
    }
}
