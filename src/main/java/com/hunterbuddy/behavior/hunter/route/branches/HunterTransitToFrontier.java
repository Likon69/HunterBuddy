package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMoveKind;
import com.hunterbuddy.behavior.hunter.flight.following.HunterPathBlockage;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMovement;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.following.HunterViewEnd;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;

public final class HunterTransitToFrontier extends Action {
    private static final int OVERSHOOT_CHUNKS = 4;
    private final HunterRoute route;
    private final HunterMovement arrival;
    private boolean reached;

    public HunterTransitToFrontier(HunterRoute route, int budget) {
        super("transit-to-frontier");
        this.route = route;
        arrival = route.movement();
        limit(budget);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        arrival.reset();
        if (route.session().area() != null) route.branch().clearLegRefusal();
        reached = false;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos end = route.navigation().point(route.branch().frontier().target(), ctx.sensors().feetY());
            boolean area = route.session().area() != null;
            long here = HunterMovement.cellOf(route.player().feet());
            boolean inside = !route.session().outsideArea(route.session().dimension(), here);
            boolean areaExit = area && HunterFrontier.isAreaExit(route.branch().frontier().id());
            boolean arrived = arrival.reached(end, HunterMoveKind.TRANSIT);
            reached = inside && (arrived || !area && reached);
            if (!reached && !area && arrival.withinFlightRange(end)) {
                arrival.finishFlightPoint();
                reached = true;
            }
            if (!reached && areaExit) {
                BlockPos past = route.navigation().point(pastTarget(route.branch().frontier()), ctx.sensors().feetY());
                if (arrival.completedNear(past)) {
                    HunterPathBlockage.forgetCompleted();
                    return fail(FailureCode.TIMEOUT, "area exit not loaded after flying past it");
                }
                arrival.aim(past, ctx);
            } else if (!reached) {
                HunterPathResult<Long> waypoint = route.movement().travelWaypoint(route.branch().frontier().target(), "FRONTIER_PATH id=" + route.branch().frontier().id());
                if (waypoint instanceof HunterPathResult.Pending<Long>) return new Running("waiting for the known-terrain frontier path");
                route.movement().aim(waypoint.require(), ctx);
            }
            if (route.branch().legRefused()) {
                return area ? fail(FailureCode.REFUSED, "area transit target refused") : Success.INSTANCE;
            }
            double distance = route.navigation().distance(route.branch().frontier().target());
            if (!Double.isFinite(route.choice().transitBestDistance())) route.choice().noteTransitDistance(distance);
            if (distance <= route.choice().transitBestDistance() - 1) {
                route.choice().noteTransitDistance(distance);
                ctx.progress("hunter frontier closer=" + route.branch().frontier().id());
            }
            if (!reached) return new Running("transferring to unvisited branch including backtracking");
            int x = HunterCell.x(route.branch().frontier().target());
            int z = HunterCell.z(route.branch().frontier().target());
            if (!route.runtime().regions().loadAt(x, z)) return new Running("loading frontier region");
            if (areaExit) {
                route.pilot().noteAreaExitReached(route.branch().frontier().areaExit());
                if (route.branch().frontier().areaExit().startsWith("entry:") && !route.pilot().areaExitReachable(route))
                    route.choice().failAreaTransit(route.branch().frontier().id());
                route.branch().chooseFrontier(null);
                route.movement().clearTarget();
                route.pilot().checkArea(route, ctx, route.choice().frontierReady(route.crossingRun().skipSelected()));
                if (route.branch().noCurrentBranch()) chainNextExit(ctx);
                return Success.INSTANCE;
            }
            HunterGrid grid = route.runtime().regions().grid();
            HunterTrailMap.Branch entered = grid.trailMap().branch(route.branch().frontier().segment());
            if (entered != null && route.choice().ledger().unseen(route.branch().frontier().id())) {
                grid.trailMap().resumeEnd(entered.id(), route.branch().frontier().heading());
                route.branchControl().resumeBand(route.branch().frontier().target(), grid.trailMap().tangent());
            } else if (route.branch().frontier().segment().isEmpty()) {
                grid.removeFrontier(route.branch().frontier().id());
                route.branchControl().selectBand(route.branch().frontier().target(), route.branch().frontier().heading(), route.pilot());
            } else if (route.navigation().era(grid, route.session().dimension(), x, z) == ChunkEra.MODERN_STORED) {
                route.branchControl().selectBand(route.branch().frontier().target(), route.branch().frontier().heading(), route.pilot());
            } else {
                HunterSegment segment = grid.segments().get(route.branch().frontier().segment());
                if (segment != null && segment.era() != ChunkEra.OLD_112) segment = null;
                if (segment == null) segment = route.navigation().nearest(grid, route.session().dimension(), x, z, route.branch().frontier().heading(),
                    route.navigation().tuning(), ChunkEra.OLD_112);
                if (segment != null) route.branchControl().select(segment, route.branch().frontier().heading());
                else route.branchControl().selectBand(route.branch().frontier().target(), route.branch().frontier().heading(), route.pilot());
            }
            if (entered != null && !route.choice().ledger().unseen(route.branch().frontier().id())) grid.trailMap().enter(entered,
                route.branch().frontier().target(), route.branch().frontier().heading());
            else if (entered == null) grid.trailMap().release();
            route.branch().endLineReach();
            if (route.choice().ledger().unseen(route.branch().frontier().id())) route.branch().modernTrail().resumeUnseenEnd(new HunterViewEnd(route.branch().
                frontier().target(), route.branch().frontier().heading()));
            ctx.progress("hunter frontier reached=" + route.branch().frontier().id());
            route.branch().rememberFrontier(route.branch().frontier());
            if (area) route.choice().stopInArea(route.branch().frontier().id());
            route.branch().chooseFrontier(null);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
    private long pastTarget(HunterFrontier frontier) {
        int x = HunterCell.x(frontier.target()), z = HunterCell.z(frontier.target());
        for (int step = OVERSHOOT_CHUNKS; step > 0; step--) {
            long cell = HunterCell.key(x + (int) Math.round(step * Math.cos(frontier.heading())),
                z + (int) Math.round(step * Math.sin(frontier.heading())));
            if (!route.navigation().trailExclusions().forbidden(cell)) return cell;
        }
        return frontier.target();
    }

    private void chainNextExit(TickContext ctx) {
        HunterFrontier next = route.pilot().nextAreaExit(route);
        if (next == null) return;
        HunterAreaTransit.start(route, next, ctx);
    }

    @Override
    protected void onActionStop(TickContext ctx, com.hunterbuddy.behavior.core.result.ExitReason reason) {
        if (reason == com.hunterbuddy.behavior.core.result.ExitReason.FAILED || reason == com.hunterbuddy.behavior.core.result.ExitReason.FAULT) route.movement().missed();
    }

}
