package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterFollowTrail extends Action {
    private final HunterRoute route;

    public HunterFollowTrail(HunterRoute route) {
        super("follow-trail");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterGrid grid = route.runtime.regions().grid();
            Long center = route.navigation.center(grid, route.dimension(), route.x(), route.z(), route.heading, route.vd(), route.tuning(), route.era());
            if (center != null) {
                double forward = (HunterCell.x(center) - HunterCell.x(route.lastKnown)) * Math.cos(route.heading)
                    + (HunterCell.z(center) - HunterCell.z(route.lastKnown)) * Math.sin(route.heading);
                if (forward >= -1 && route.reachedTrail(center)) ctx.progress("hunter trail reached=" + center);
            }
            long projected = route.navigation.ahead(route.lastKnown, route.heading, route.vd());
            Long next = route.navigation.center(grid, route.dimension(), HunterCell.x(projected), HunterCell.z(projected), route.heading,
                route.vd(), route.tuning(), route.era());
            if (next != null) {
                route.aim(next, ctx);
                route.traceBand(next);
                HunterSegment continuation = route.navigation.nearest(grid, route.dimension(), HunterCell.x(next), HunterCell.z(next), route.heading, route.tuning(), route.era());
                if (continuation != null) {
                    route.segment = continuation;
                    double direction = continuation.heading();
                    if (Math.cos(direction - route.heading) < 0) direction += Math.PI;
                    route.heading = direction;
                } else route.turnTowardBand(next);
                return new Running("following old band without turning at junctions");
            }
            if (waitingForChunks(grid, projected, ctx.tick())) return new Running("waiting for chunks ahead to load");
            route.gapOrigin = route.lastKnown;
            for (int step = 1; step < route.vd(); step++) {
                long probe = route.navigation.ahead(route.lastKnown, route.heading, step);
                Long edge = route.navigation.center(grid, route.dimension(), HunterCell.x(probe), HunterCell.z(probe),
                    route.heading, route.vd(), route.tuning(), route.era());
                if (edge == null) break;
                route.gapOrigin = edge;
            }
            route.lastKnown = route.gapOrigin;
            route.gap = 0;
            route.runtime.log("GAP_START segment=" + (route.segment == null ? "none" : route.segment.id()));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private boolean waitingForChunks(HunterGrid grid, long projected, long tick) {
        if (!route.navigation.unloaded(grid, HunterCell.x(projected), HunterCell.z(projected), route.heading, route.vd())) {
            route.unseenSince = -1;
            return false;
        }
        if (route.unseenSince < 0) route.unseenSince = tick;
        if (tick - route.unseenSince < route.settings.integer("unseen-wait-seconds") * 20L) return true;
        route.unseenSince = -1;
        return false;
    }
}
