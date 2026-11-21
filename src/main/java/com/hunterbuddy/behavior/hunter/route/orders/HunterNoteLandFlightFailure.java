package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteLandFlightFailure extends Action {
    private final HunterRoute route;

    public HunterNoteLandFlightFailure(HunterRoute route) {
        super("note-land-flight-failure");
        this.route = route;
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        route.runtime().log("LAND_ORDER state=retry reason=" + route.runState().failure(ctx));
        return Success.INSTANCE;
    }
}
