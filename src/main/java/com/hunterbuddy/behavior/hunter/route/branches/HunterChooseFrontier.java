package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterFrontierChosen;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterEndWhenNothingToAcquire;
import com.hunterbuddy.behavior.hunter.route.composition.HunterFinishRun;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteEnd;
import com.hunterbuddy.behavior.hunter.search.HunterNearestBranch;

public final class HunterChooseFrontier extends Action {
    private static final int FRONTIER_WAIT_LOG_TICKS = 100;
    private final HunterRoute route;
    private boolean noNearestLogged;

    public HunterChooseFrontier(HunterRoute route) {
        super("choose-frontier");
        this.route = route;
        limit(route.settings().integer("acquire-seconds") * 20 - 1);
    }

    @Override
    protected void onActionStart(TickContext ctx) { noNearestLogged = false; }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) {
        if (reason == ExitReason.FAILED || reason == ExitReason.ABORTED) route.choice().deferWaiting();
        if (route.session().area() == null && reason == ExitReason.FAILED && route.acquisition().returned()) {
            if (!noNearestLogged && HunterNearestBranch.begin(route, ctx.tick(), ctx.sensors().feetY(), "RETURN")) {
                route.acquisition().clearReturned();
                route.acquisition().clearEmptyVerdicts();
                return;
            }
            int verdicts = route.acquisition().noteNothingToAcquire();
            route.runtime().log("FRONTIER_NONE reason=saved-read-unavailable-after-return verdicts=" + verdicts + "/" + HunterEndWhenNothingToAcquire.VERDICTS);
            route.branch().exhaustFrontiers();
            if (verdicts >= HunterEndWhenNothingToAcquire.VERDICTS) {
                route.acquisition().clearReturned();
                HunterFinishRun.finish(route, new HunterRouteEnd(HunterRouteEnd.Kind.NOTHING_TO_ACQUIRE, "nothing to acquire after the return, " + verdicts + " verdicts"));
            }
        }
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            boolean ready = route.choice().frontierReady(route.crossingRun().skipSelected());
            if (route.session().area() != null && (route.pilot().areaExitReachable(route) || (ready ? route.choice().next() == null : route.choice().areaSelectionExpired())))
                return route.pilot().checkArea(route, ctx, ready);
            if (!ready) {
                if (ctx.tick() % FRONTIER_WAIT_LOG_TICKS == 0) route.runtime().log("FRONTIER_WAIT " + route.choice().waitReason());
                if (route.session().area() == null && route.acquisition().returned() && !route.choice().fieldPending()) {
                    if (HunterNearestBranch.begin(route, ctx.tick(), ctx.sensors().feetY(), "RETURN")) {
                        route.acquisition().clearReturned();
                        route.acquisition().clearEmptyVerdicts();
                        return new Running("flying to the nearest known branch after the return");
                    }
                    if (!noNearestLogged) route.runtime().log("RETURN_NEAREST_NONE reason=no admitted branch with an unknown path " + route.choice().waitReason());
                    noNearestLogged = true;
                }
                return new Running("reading saved frontier without loading remote cells");
            }
            if (route.choice().next() == null) {
                route.runtime().log("FRONTIER_NONE " + route.choice().discardSummary());
                route.branch().exhaustFrontiers();
                return Success.INSTANCE;
            }
            int count = route.choice().selectNext();
            HunterFrontierChosen.note(route, count);
            route.branch().chooseFrontier(route.choice().next());
            if (route.choice().unknownPath(route.branch().frontier())) route.branch().beginLineReach(route.branch().frontier());
            route.branch().reopenFrontiers();
            route.choice().noteTransitDistance(Double.POSITIVE_INFINITY);
            route.choice().forgetSavedFrontier();
            route.acquisition().clearReturned();
            route.acquisition().clearEmptyVerdicts();
            route.navigation().paths().forget();
            HunterPathResult<Long> waypoint = route.movement().travelWaypoint(route.choice().next().target(), "FRONTIER_PATH id=" + route.choice().next().id());
            if (!(waypoint instanceof HunterPathResult.Pending<Long>)) route.movement().aim(waypoint.require(), ctx);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
