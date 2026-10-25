package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterChooseFrontier extends Action {
    private final HunterRoute route;

    public HunterChooseFrontier(HunterRoute route) {
        super("choose-frontier");
        this.route = route;
        limit(route.settings.integer("acquire-seconds") * 20);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!route.choice.frontierReady()) return new Running("reading saved frontier without loading remote cells");
            if (route.choice.next() == null) { route.frontierExhausted = true; return Success.INSTANCE; }
            int count = route.choice.selectNext();
            route.frontier = route.choice.next();
            if (route.choice.unknownPath(route.frontier)) route.beginLineReach(route.frontier);
            route.frontierExhausted = false;
            route.transitBestDistance = Double.POSITIVE_INFINITY;
            route.choice.forgetSavedFrontier();
            route.paths.forget();
            HunterPathResult<Long> waypoint = route.travelWaypoint(route.choice.next().target(), "FRONTIER_PATH id=" + route.choice.next().id());
            if (!(waypoint instanceof HunterPathResult.Pending<Long>)) route.aim(waypoint.require(), ctx);
            route.runtime.log("FRONTIER_SELECTED id=" + route.choice.next().id() + " priority=" + route.choice.next().priority()
                + " travelCost=" + (1 + route.travelDistance(route.runtime.regions().grid(), route.player.x() / 16, route.player.z() / 16, route.choice.next().target()))
                + " attempt=" + count);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
