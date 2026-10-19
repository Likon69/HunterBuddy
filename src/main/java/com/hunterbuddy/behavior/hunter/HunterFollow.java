package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterFollow extends Node {
    private final HunterRoute route;

    public HunterFollow(HunterRoute route) { super("hunter-follow-current-centerline"); this.route = route; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        HunterGrid grid = route.runtime.regions().grid();
        if (grid == null || route.lastKnown == null) { route.endBranch("current trail unavailable", false); return Success.INSTANCE; }
        if (route.segment != null && route.highways.follows(route.dimension, route.segment, route.tuning())) {
            route.phase = HunterRoute.Phase.SELECT;
            return Success.INSTANCE;
        }
        Long center = route.navigation.center(grid, route.dimension, route.x(), route.z(), route.heading, route.vd(), route.tuning());
        if (center != null) {
            double forward = (HunterCell.x(center) - HunterCell.x(route.lastKnown)) * Math.cos(route.heading)
                + (HunterCell.z(center) - HunterCell.z(route.lastKnown)) * Math.sin(route.heading);
            if (forward >= -1) route.lastKnown = center;
        }
        long projected = route.navigation.ahead(route.lastKnown, route.heading, route.vd());
        Long next = route.navigation.center(grid, route.dimension, HunterCell.x(projected), HunterCell.z(projected), route.heading,
            route.vd(), route.tuning());
        if (next != null) {
            route.aim(next, ctx);
            HunterSegment continuation = route.navigation.nearest(grid, route.dimension, HunterCell.x(next), HunterCell.z(next), route.heading, route.tuning());
            if (continuation != null) {
                route.segment = continuation;
                double direction = continuation.heading();
                if (Math.cos(direction - route.heading) < 0) direction += Math.PI;
                route.heading = direction;
            }
            return new Running("following old band without turning at junctions");
        }
        route.gapOrigin = route.lastKnown;
        for (int step = 1; step < route.vd(); step++) {
            long probe = route.navigation.ahead(route.lastKnown, route.heading, step);
            Long edge = route.navigation.center(grid, route.dimension, HunterCell.x(probe), HunterCell.z(probe),
                route.heading, route.vd(), route.tuning());
            if (edge == null) break;
            route.gapOrigin = edge;
        }
        route.lastKnown = route.gapOrigin;
        route.gap = 0;
        route.phase = HunterRoute.Phase.GAP;
        route.runtime.log("GAP_START segment=" + (route.segment == null ? "none" : route.segment.id()));
        return Success.INSTANCE;
    }
}
