package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterSelectFrontier extends Node {
    private final HunterRoute route;

    public HunterSelectFrontier(HunterRoute route) { super("hunter-select-priority-over-travel-cost"); this.route = route; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (!route.frontierReady()) return new Running("reading saved frontier without loading remote cells");
        if (route.next == null) { route.returnHome("all available private branches exhausted"); return Success.INSTANCE; }
        int count = route.attempts.merge(route.next.id(), 1, Integer::sum);
        if (count >= route.settings.integer("branch-attempts")) route.deferred.add(route.next.id());
        route.phase = HunterRoute.Phase.TRANSIT;
        route.saved = null;
        route.aim(route.next.target(), ctx);
        if (route.phase == HunterRoute.Phase.SELECT) route.deferred.add(route.next.id());
        route.runtime.log("FRONTIER_SELECTED id=" + route.next.id() + " priority=" + route.next.priority()
            + " travelCost=" + (1 + route.distance(route.next.target())) + " attempt=" + count);
        return Success.INSTANCE;
    }
}
