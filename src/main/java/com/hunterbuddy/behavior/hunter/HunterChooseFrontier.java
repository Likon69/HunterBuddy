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
            if (!route.frontierReady()) return new Running("reading saved frontier without loading remote cells");
            if (route.next == null) { route.frontierExhausted = true; return Success.INSTANCE; }
            int count = route.attempts.merge(route.next.id(), 1, Integer::sum);
            if (count >= route.settings.integer("branch-attempts")) route.deferred.add(route.next.id());
            route.frontier = route.next;
            route.frontierExhausted = false;
            route.transitBestDistance = Double.POSITIVE_INFINITY;
            route.saved = null;
            Long waypoint = route.travelWaypoint(route.next.target(), "FRONTIER_PATH id=" + route.next.id(), true);
            if (waypoint != null) route.aim(waypoint, ctx);
            if (route.legRefused) route.deferred.add(route.next.id());
            route.runtime.log("FRONTIER_SELECTED id=" + route.next.id() + " priority=" + route.next.priority()
                + " travelCost=" + (1 + route.travelDistance(route.runtime.regions().grid(), route.player.x() / 16, route.player.z() / 16, route.next.target()))
                + " attempt=" + count);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
