package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterChooseFrontier extends Action {
    private static final int FRONTIER_WAIT_LOG_TICKS = 100;
    private final HunterRoute route;

    public HunterChooseFrontier(HunterRoute route) {
        super("choose-frontier");
        this.route = route;
        limit(route.settings().integer("acquire-seconds") * 20);
    }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) {
        if (reason == ExitReason.FAILED || reason == ExitReason.ABORTED) route.choice().deferWaiting();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!route.choice().frontierReady(route.crossingRun().skipSelected())) {
                if (ctx.tick() % FRONTIER_WAIT_LOG_TICKS == 0) route.runtime().log("FRONTIER_WAIT " + route.choice().waitReason());
                return new Running("reading saved frontier without loading remote cells");
            }
            if (route.choice().next() == null) {
                route.runtime().log("FRONTIER_NONE " + route.choice().discardSummary());
                route.branch().exhaustFrontiers();
                return Success.INSTANCE;
            }
            int count = route.choice().selectNext();
            route.branch().chooseFrontier(route.choice().next());
            if (route.choice().unknownPath(route.branch().frontier())) route.branch().beginLineReach(route.branch().frontier());
            route.branch().reopenFrontiers();
            route.choice().noteTransitDistance(Double.POSITIVE_INFINITY);
            route.choice().forgetSavedFrontier();
            route.navigation().paths().forget();
            HunterPathResult<Long> waypoint = route.movement().travelWaypoint(route.choice().next().target(), "FRONTIER_PATH id=" + route.choice().next().id());
            if (!(waypoint instanceof HunterPathResult.Pending<Long>)) route.movement().aim(waypoint.require(), ctx);
            route.runtime().log("FRONTIER_SELECTED id=" + route.choice().next().id() + " priority=" + route.choice().next().priority()
                + " travelCost=" + (1 + route.navigation().travelDistance(route.runtime().regions().grid(), route.player().x() / 16, route.player().z() / 16,
                    route.choice().next().target()))
                + " attempt=" + count);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
