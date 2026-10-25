package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

final class HunterClearRefusedFlightTarget extends Action {
    private final HunterRoute route;

    HunterClearRefusedFlightTarget(HunterRoute route) {
        super("clear-refused-flight-target");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        route.target = null;
        if (route.flightPlan != null) route.flightPlan.destination = null;
        return Success.INSTANCE;
    }
}
