package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterFinishDirectLanding extends Action {
    private final HunterRoute route;

    public HunterFinishDirectLanding(HunterRoute route) {
        super("finish-fly-here-landed");
        this.route = route;
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        route.runtime().log("FLY_HERE state=landed");
        double away = Math.hypot(route.player().feet().getX() + 0.5 - (route.navigation().point(route.pilot().directOrderCell(), route.player().feet().getY()).getX() + 0.5),
            route.player().feet().getZ() + 0.5 - (route.navigation().point(route.pilot().directOrderCell(), route.player().feet().getY()).getZ() + 0.5));
        route.pilot().finishDirectOrder(HunterOrderState.DONE, away <= HunterLandingFloorSearch.RADIUS ? "landed at the point" : "landed on the nearest dry floor, " + Math.round(away) + " blocks from the point");
        HunterBotPause.pauseAfterOrder();
        route.runtime().log("FLY_HERE state=paused reason=landed, waiting for the next order");
        return Success.INSTANCE;
    }
}
