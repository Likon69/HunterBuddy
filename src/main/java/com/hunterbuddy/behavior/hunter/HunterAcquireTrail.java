package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterAcquireTrail extends Action {
    private final HunterRoute route;

    public HunterAcquireTrail(HunterRoute route) {
        super("acquire-trail");
        this.route = route;
        limit(route.settings.integer("acquire-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) { route.nothingToAcquire = false; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        route.nothingToAcquire = false;
        try {
            HunterGrid grid = route.runtime.regions().grid();
            if (grid == null || !route.memoryLoaded()) return waiting(ctx, "waiting for regional memory and perception");
            double heading = route.acquisitionHeading();
            HunterSegment segment = route.navigation.nearest(grid, route.dimension(), route.x(), route.z(), heading, route.tuning(), ChunkEra.OLD_112);
            if (segment != null) {
                route.select(segment, heading);
                route.aim(route.lastKnown, ctx);
                route.markAcquired();
                route.waiting(null, ctx.tick());
                return Success.INSTANCE;
            }
            HunterBand band = band(grid, heading);
            if (band != null) {
                route.selectBand(band.center(), heading);
                route.aim(band.center(), ctx);
                route.markAcquired();
                route.waiting(null, ctx.tick());
                return Success.INSTANCE;
            }
            Long modern = route.navigation.modernTrail(grid, route.dimension(), route.x(), route.z(),
                route.world.client().options.getClampedViewDistance(), route.tuning());
            if (modern != null) {
                route.selectBand(modern, heading);
                route.observeVisibleTrail(ctx);
                HunterVisibleTrail view = route.modernTrail == null ? null : route.modernTrail.view();
                Long target = view == null ? null : view.target();
                route.aim(target == null ? modern : target, ctx);
                route.markAcquired();
                route.waiting(null, ctx.tick());
                return Success.INSTANCE;
            }
            if (!route.frontierReady()) return waiting(ctx, "waiting for saved private frontier");
            if (route.next == null) {
                route.nothingToAcquire = true;
                route.retryFrontierRead();
                route.waiting("no private trail in sight (highway excluded)", ctx.tick());
                return new Running("no private trail band under the player in the look direction");
            }
            route.frontier = route.next;
            route.frontierExhausted = false;
            route.aim(route.frontier.target(), ctx);
            route.markAcquired();
            route.waiting(null, ctx.tick());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private HunterBand band(HunterGrid grid, double heading) {
        int vd = route.vd();
        int ahead = route.settings.integer("acquire-band-chunks");
        HunterBand center = route.navigation.center(grid, route.dimension(), route.x(), route.z(), heading, vd, route.tuning(), ChunkEra.OLD_112);
        if (center == null || route.distance(center.center()) > vd) return null;
        for (int step = 1; step <= ahead; step++) {
            long probe = route.navigation.ahead(center.center(), heading, step);
            if (route.navigation.center(grid, route.dimension(), HunterCell.x(probe), HunterCell.z(probe), heading, vd,
                route.tuning(), ChunkEra.OLD_112) == null) return null;
        }
        return center;
    }

    private NodeResult waiting(TickContext ctx, String reason) {
        route.waiting(reason, ctx.tick());
        return new Running(reason);
    }
}
