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
    private Long skipped;

    public HunterFollowTrail(HunterRoute route) {
        super("follow-trail");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (route.modernTrail != null) {
                HunterVisibleTrail view = route.modernTrail.view();
                if (view == null || view.lost()) return new Running("waiting for a visible modern trail target");
                route.modernTrail.noteFollow(ctx, route.highways, route.dimension());
                route.aim(view.target(), ctx);
                route.heading = route.modernTrail.turn();
                if (view.anchor() != null) route.lastKnown = view.anchor();
                return new Running("following the center of the visible connected trail");
            }
            HunterGrid grid = route.runtime.regions().grid();
            route.noteRecent(HunterCell.key(route.x(), route.z()));
            HunterBand center = route.navigation.center(grid, route.dimension(), route.x(), route.z(), route.heading, route.vd(), route.tuning(), route.era());
            if (center != null) {
                double forward = (HunterCell.x(center.center()) - HunterCell.x(route.lastKnown)) * Math.cos(route.heading)
                    + (HunterCell.z(center.center()) - HunterCell.z(route.lastKnown)) * Math.sin(route.heading);
                if (forward >= -1) route.lastKnown = center.center();
            }
            long projected = route.navigation.ahead(route.lastKnown, route.heading, route.vd());
            HunterBand next = route.navigation.center(grid, route.dimension(), HunterCell.x(projected), HunterCell.z(projected), route.heading,
                route.vd(), route.tuning(), route.era());
            if (next != null && route.flownBefore(next.center())) {
                if (skipped == null || skipped != next.center()) route.runtime.log("BAND_SKIPPED_VISITED center=" + HunterCell.x(next.center()) + "," + HunterCell.z(next.center()));
                skipped = next.center();
                next = null;
            }
            if (next != null) {
                route.aim(next.center(), ctx);
                route.traceBand(next.center());
                HunterSegment continuation = route.navigation.nearest(grid, route.dimension(), HunterCell.x(next.center()), HunterCell.z(next.center()), route.heading, route.tuning(), route.era());
                if (continuation != null) {
                    route.segment = continuation;
                    double direction = continuation.heading();
                    if (Math.cos(direction - route.heading) < 0) direction += Math.PI;
                    route.heading = direction;
                } else route.turnTowardBand(next.center());
                return new Running("following old band without turning at junctions");
            }
            if (waitingForChunks(grid, projected, ctx.tick())) return new Running("waiting for chunks ahead to load");
            route.gapOrigin = route.lastKnown;
            for (int step = 1; step < route.vd(); step++) {
                long probe = route.navigation.ahead(route.lastKnown, route.heading, step);
                HunterBand edge = route.navigation.center(grid, route.dimension(), HunterCell.x(probe), HunterCell.z(probe),
                    route.heading, route.vd(), route.tuning(), route.era());
                if (edge == null) break;
                route.gapOrigin = edge.center();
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
