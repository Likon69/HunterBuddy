package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterRefuseOrderFlight extends Action {
    private final HunterRoute route;

    public HunterRefuseOrderFlight(HunterRoute route) {
        super("refuse-order-flight");
        this.route = route;
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        route.pilot().finishDirectOrder(HunterOrderState.REFUSED, route.runState().failure(ctx));
        return Success.INSTANCE;
    }
}
