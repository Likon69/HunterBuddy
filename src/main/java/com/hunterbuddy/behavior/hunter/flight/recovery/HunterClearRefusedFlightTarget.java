package com.hunterbuddy.behavior.hunter.flight.recovery;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterClearRefusedFlightTarget extends Action {
    private final HunterRoute route;

    public HunterClearRefusedFlightTarget(HunterRoute route) {
        super("clear-refused-flight-target");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        route.movement().clearTarget();
        if (route.movement().flightPlan() != null) route.movement().flightPlan().course().clearRefusedDestination();
        return Success.INSTANCE;
    }
}
