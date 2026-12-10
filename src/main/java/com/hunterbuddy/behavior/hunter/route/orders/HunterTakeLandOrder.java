package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterTakeLandOrder extends Action {
    private final HunterRoute route;

    public HunterTakeLandOrder(HunterRoute route) {
        super("take-land-order");
        this.route = route;
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        HunterMapOrders.takeLand(route.runtime().world().server());
        HunterMapOrders.takeSelection(route.runtime().world().server());
        route.pilot().cancelSelectionApproach();
        route.runtime().log("LAND_ORDER state=landed");
        HunterMapOrders.ended(route.runtime().world().server(), "land: done");
        route.runtime().log("LAND_ORDER state=accepted gliding=" + ctx.sensors().gliding());
        return Success.INSTANCE;
    }
}
