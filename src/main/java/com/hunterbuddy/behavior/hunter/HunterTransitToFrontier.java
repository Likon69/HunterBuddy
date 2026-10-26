package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterTransitToFrontier extends Action {
    private final HunterRoute route;
    private final HunterMovement arrival;
    private boolean reached;

    public HunterTransitToFrontier(HunterRoute route, int budget) {
        super("transit-to-frontier");
        this.route = route;
        arrival = route.movement;
        limit(budget);
    }

    @Override
    protected void onActionStart(TickContext ctx) { arrival.reset(); reached = false; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            reached |= arrival.reached(route.navigation.point(route.frontier.target(), ctx.sensors().feetY()), HunterMoveKind.TRANSIT);
            if (!reached) {
                HunterPathResult<Long> waypoint = route.travelWaypoint(route.frontier.target(), "FRONTIER_PATH id=" + route.frontier.id());
                if (waypoint instanceof HunterPathResult.Pending<Long>) return new Running("waiting for the known-terrain frontier path");
                route.aim(waypoint.require(), ctx);
            }
            if (route.legRefused) return Success.INSTANCE;
            double distance = route.distance(route.frontier.target());
            if (!Double.isFinite(route.transitBestDistance)) route.transitBestDistance = distance;
            if (distance <= route.transitBestDistance - 1) {
                route.transitBestDistance = distance;
                ctx.progress("hunter frontier closer=" + route.frontier.id());
            }
            if (!reached) return new Running("transferring to unvisited branch including backtracking");
            int x = HunterCell.x(route.frontier.target());
            int z = HunterCell.z(route.frontier.target());
            if (!route.runtime.regions().loadAt(x, z)) return new Running("loading frontier region");
            HunterGrid grid = route.runtime.regions().grid();
            HunterTrailMap.Branch entered = grid.trailMap.branch(route.frontier.segment());
            if (entered != null && route.ledger.unseen(route.frontier.id())) {
                grid.trailMap.resumeEnd(entered.id(), route.frontier.heading());
                route.resumeBand(route.frontier.target(), grid.trailMap.tangent());
            } else if (route.frontier.segment().isEmpty()) {
                grid.removeFrontier(route.frontier.id());
                route.selectBand(route.frontier.target(), route.frontier.heading());
            } else if (route.navigation.era(grid, route.dimension(), x, z) == ChunkEra.MODERN_STORED) {
                route.selectBand(route.frontier.target(), route.frontier.heading());
            } else {
                HunterSegment segment = grid.segments.get(route.frontier.segment());
                if (segment != null && segment.era() != ChunkEra.OLD_112) segment = null;
                if (segment == null) segment = route.navigation.nearest(grid, route.dimension(), x, z, route.frontier.heading(), route.tuning(), ChunkEra.OLD_112);
                if (segment != null) route.select(segment, route.frontier.heading());
                else route.selectBand(route.frontier.target(), route.frontier.heading());
            }
            if (entered != null && !route.ledger.unseen(route.frontier.id())) grid.trailMap.enter(entered, route.frontier.target(), route.frontier.heading());
            else if (entered == null) grid.trailMap.release();
            route.endLineReach();
            if (route.ledger.unseen(route.frontier.id())) route.modernTrail.resumeUnseenEnd(new HunterViewEnd(route.frontier.target(), route.frontier.heading()));
            ctx.progress("hunter frontier reached=" + route.frontier.id());
            route.branchFrontier = route.frontier;
            route.frontier = null;
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
    @Override
    protected void onActionStop(TickContext ctx, com.hunterbuddy.behavior.core.ExitReason reason) {
        if (reason == com.hunterbuddy.behavior.core.ExitReason.FAILED || reason == com.hunterbuddy.behavior.core.ExitReason.FAULT) route.movement.missed();
    }

}
