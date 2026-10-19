package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterAcquire extends Node {
    private final HunterRoute route;

    public HunterAcquire(HunterRoute route) { super("hunter-acquire-private-old-trail"); this.route = route; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        HunterGrid grid = route.runtime.regions().grid();
        if (grid == null) return new Running("waiting for regional memory and perception");
        double heading = Math.toRadians(route.world.client().player.getYaw() + 90);
        HunterSegment segment = route.navigation.nearest(grid, route.dimension, route.x(), route.z(), heading, route.tuning());
        if (segment != null) {
            route.select(segment, heading);
            route.aim(route.lastKnown, ctx);
            return Success.INSTANCE;
        }
        if (!route.frontierReady()) return new Running("waiting for saved private frontier");
        if (route.next == null) { route.retryFrontierRead(); return new Running("waiting for an observed private old segment"); }
        route.phase = HunterRoute.Phase.TRANSIT;
        route.aim(route.next.target(), ctx);
        return Success.INSTANCE;
    }
}
