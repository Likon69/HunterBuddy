package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterGap extends Node {
    private final HunterRoute route;

    public HunterGap(HunterRoute route) { super("hunter-cross-tolerated-gap"); this.route = route; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        int tolerance = (int) Math.ceil(Math.max(route.tuning().minGap(),
            route.tuning().gapMultiplier() * (route.segment == null ? 0 : route.segment.gapMedian())));
        route.gap = Math.max(0, (int) Math.floor((route.x() - HunterCell.x(route.gapOrigin)) * Math.cos(route.heading)
            + (route.z() - HunterCell.z(route.gapOrigin)) * Math.sin(route.heading)));
        long probe = route.navigation.ahead(route.gapOrigin, route.heading, Math.min(tolerance + 1, route.gap + route.vd()));
        HunterGrid grid = route.runtime.regions().grid();
        Long next = grid == null ? null : route.navigation.center(grid, route.dimension, HunterCell.x(probe), HunterCell.z(probe),
            route.heading, route.vd(), route.tuning());
        if (next != null) {
            route.aim(next, ctx);
            if (route.distance(next) <= 2) { route.lastKnown = next; route.phase = HunterRoute.Phase.FOLLOW; return Success.INSTANCE; }
            return new Running("old continuation visible across gap");
        }
        if (route.gap >= tolerance) { route.searchIndex = 0; route.phase = HunterRoute.Phase.SEARCH; return Success.INSTANCE; }
        route.aim(route.navigation.ahead(route.gapOrigin, route.heading, Math.min(tolerance, route.gap + route.vd())), ctx);
        return new Running("continuing on unchanged gap heading within measured tolerance");
    }
}
