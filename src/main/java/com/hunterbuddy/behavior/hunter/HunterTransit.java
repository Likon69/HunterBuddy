package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterTransit extends Node {
    private final HunterRoute route;

    public HunterTransit(HunterRoute route) { super("hunter-transfer-or-backtrack-to-frontier"); this.route = route; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (route.next == null) { route.phase = HunterRoute.Phase.SELECT; return Success.INSTANCE; }
        route.aim(route.next.target(), ctx);
        if (route.phase != HunterRoute.Phase.TRANSIT) { route.deferred.add(route.next.id()); return Success.INSTANCE; }
        if (route.distance(route.next.target()) > 2) return new Running("transferring to unvisited branch including backtracking");
        int x = HunterCell.x(route.next.target());
        int z = HunterCell.z(route.next.target());
        if (!route.runtime.regions().loadAt(x, z)) return new Running("loading frontier region");
        HunterGrid grid = route.runtime.regions().grid();
        HunterSegment segment = grid.segments.get(route.next.segment());
        if (segment == null) segment = route.navigation.nearest(grid, route.dimension, x, z, route.next.heading(), route.tuning());
        if (segment != null) route.select(segment, route.next.heading());
        else {
            route.heading = route.next.heading();
            route.lastKnown = route.next.target();
            route.phase = HunterRoute.Phase.FOLLOW;
        }
        route.noOldSince = -1;
        return Success.INSTANCE;
    }
}
