package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.Comparator;
import net.minecraft.util.math.BlockPos;

public final class HunterAcquireTrail extends Action {
    private static final int ARRIVAL_VIEW_WAIT_TICKS = 20 * 20;
    private static final double ARRIVAL_VIEW_LOADED_RATIO = 0.9;
    private long arrivalWaitStarted;
    private boolean arrivalViewLogged;
    private final HunterRoute route;

    public HunterAcquireTrail(HunterRoute route) {
        super("acquire-trail");
        this.route = route;
        limit(budgetTicks(route));
    }

    static int budgetTicks(HunterRoute route) {
        return route.settings.integer("acquire-seconds") * 20 + (route.arrival ? ARRIVAL_VIEW_WAIT_TICKS : 0);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        route.nothingToAcquire = false;
        arrivalWaitStarted = ctx.tick();
        arrivalViewLogged = false;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        route.nothingToAcquire = false;
        try {
            HunterGrid grid = route.runtime.regions().grid();
            if (grid == null || !route.memoryLoaded()) return waiting(ctx, "waiting for regional memory and perception");
            ArrivalView view = route.arrival && (ctx.tick() - arrivalWaitStarted < ARRIVAL_VIEW_WAIT_TICKS || !arrivalViewLogged) ? arrivalView(grid) : null;
            if (view != null && ctx.tick() - arrivalWaitStarted < ARRIVAL_VIEW_WAIT_TICKS && !view.ready()) {
                return waiting(ctx, "waiting for the arrival view to load");
            }
            if (view != null && !arrivalViewLogged) {
                arrivalViewLogged = true;
                route.runtime.log("ARRIVAL_VIEW seen=" + view.seen() + "/" + view.total() + " oldChunks=" + view.old() + "/" + view.total() + " genArrivals=" + view.generated()
                    + " waited=" + (ctx.tick() - arrivalWaitStarted) + " ready=" + view.ready());
            }
            double heading = route.acquisitionHeading();
            HunterSegment segment = route.navigation.nearest(grid, route.dimension(), route.x(), route.z(), heading, route.tuning(), ChunkEra.OLD_112, route.arrival);
            if (segment != null) {
                if (route.arrival) heading = direction(segment.centerline().stream()
                    .max(Comparator.comparingDouble(cell -> distance(cell, ctx))).orElseThrow(), ctx);
                route.select(segment, heading);
                route.aim(route.lastKnown, ctx);
                noteTrailAfterCrossing();
                route.markAcquired();
                route.waiting(null, ctx.tick());
                return Success.INSTANCE;
            }
            HunterBand band = route.arrival ? arrivalBand(grid) : band(grid, heading);
            if (band != null) {
                if (route.arrival) heading = direction(band.center(), ctx);
                followBand(band.center(), heading, ctx);
                return Success.INSTANCE;
            }
            Long modern = route.navigation.modernTrail(grid, route.dimension(), route.x(), route.z(),
                route.player.viewDistance(), route.tuning(), route.settings.integer("modern-highway-corridor"));
            if (modern != null) {
                followBand(modern, heading, ctx);
                return Success.INSTANCE;
            }
            HunterCrossing crossing = route.openCrossing();
            if (crossing != null) {
                route.nothingFoundAfterCrossing();
                route.markAcquired();
                route.waiting(null, ctx.tick());
                route.runtime.log("CROSSING_EMPTY crossing=" + crossing.id());
                return Success.INSTANCE;
            }
            if (!route.choice.frontierReady()) return waiting(ctx, "waiting for saved private frontier");
            if (route.choice.next() == null) {
                route.nothingToAcquire = true;
                route.choice.retryFrontierRead();
                route.waiting("no private trail in sight (highway excluded)", ctx.tick());
                return new Running("no private trail band under the player in the look direction");
            }
            route.choice.selectNext();
            route.frontier = route.choice.next();
            route.frontierExhausted = false;
            if (route.arrival) route.nothingFoundAfterCrossing();
            route.markAcquired();
            route.paths.forget();
            HunterPathResult<Long> waypoint = route.travelWaypoint(route.frontier.target(), "FRONTIER_PATH id=" + route.frontier.id());
            if (!(waypoint instanceof HunterPathResult.Pending<Long>)) route.aim(waypoint.require(), ctx);
            route.waiting(null, ctx.tick());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void followBand(long center, double direction, TickContext ctx) {
        route.selectBand(center, direction);
        route.observeVisibleTrail(ctx);
        if (route.modernTrail != null) route.heading = route.modernTrail.steadyHeading();
        HunterMapView view = route.modernTrail == null ? null : route.modernTrail.view();
        Long target = view == null ? null : view.target();
        route.aim(target == null ? center : target, ctx);
        noteTrailAfterCrossing();
        route.markAcquired();
        route.waiting(null, ctx.tick());
    }

    private record ArrivalView(int seen, int total, int old, int generated) {
        boolean ready() { return seen >= total * ARRIVAL_VIEW_LOADED_RATIO; }
    }

    private ArrivalView arrivalView(HunterGrid grid) {
        int radius = Math.max(0, route.player.viewDistance() - 1);
        int seen = 0;
        int total = 0;
        int old = 0;
        int generated = 0;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            if (dx * dx + dz * dz > radius * radius) continue;
            int x = route.x() + dx;
            int z = route.z() + dz;
            total++;
            ChunkEra era = route.navigation.era(grid, route.dimension(), x, z);
            if (era == ChunkEra.OLD_112) old++;
            HunterCell cell = grid.cell(x, z);
            if (cell != null && cell.arrival() == HunterCell.Arrival.GEN) generated++;
            var point = new BlockPos(x * 16 + 8, route.player.feet().getY(), z * 16 + 8);
            if (route.player.loaded(point) && era != ChunkEra.UNSEEN) seen++;
        }
        return new ArrivalView(seen, total, old, generated);
    }

    private void noteTrailAfterCrossing() {
        if (route.arrival) route.trailFoundAfterCrossing();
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

    private HunterBand arrivalBand(HunterGrid grid) {
        HunterBand nearest = null;
        for (int step = 0; step < 16; step++) {
            HunterBand candidate = band(grid, step * Math.PI / 8);
            if (candidate != null && (nearest == null || route.distance(candidate.center()) < route.distance(nearest.center()))) nearest = candidate;
        }
        return nearest;
    }

    private double direction(long cell, TickContext ctx) {
        return Math.atan2(HunterCell.z(cell) * 16.0 + 8 - ctx.sensors().z(), HunterCell.x(cell) * 16.0 + 8 - ctx.sensors().x());
    }

    private double distance(long cell, TickContext ctx) {
        return Math.hypot(HunterCell.x(cell) * 16.0 + 8 - ctx.sensors().x(), HunterCell.z(cell) * 16.0 + 8 - ctx.sensors().z());
    }

    private NodeResult waiting(TickContext ctx, String reason) {
        route.waiting(reason, ctx.tick());
        return new Running(reason);
    }
}
