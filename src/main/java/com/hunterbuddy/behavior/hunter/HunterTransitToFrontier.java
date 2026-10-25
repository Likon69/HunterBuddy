package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterTransitToFrontier extends Action {
    private static final int ARRIVAL_BLOCKS = 64;
    private static final int PASSAGE_BLOCKS = 128;
    private final HunterRoute route;
    private double closestBlocks;
    private boolean reached;

    public HunterTransitToFrontier(HunterRoute route, int budget) {
        super("transit-to-frontier");
        this.route = route;
        limit(budget);
    }

    @Override
    protected void onActionStart(TickContext ctx) { closestBlocks = Double.POSITIVE_INFINITY; reached = false; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            Long waypoint = route.travelWaypoint(route.frontier.target(), "FRONTIER_PATH id=" + route.frontier.id(), false);
            if (waypoint != null) route.aim(waypoint, ctx);
            if (route.legRefused) return Success.INSTANCE;
            double distance = route.distance(route.frontier.target());
            if (!Double.isFinite(route.transitBestDistance)) route.transitBestDistance = distance;
            if (distance <= route.transitBestDistance - 1) {
                route.transitBestDistance = distance;
                ctx.progress("hunter frontier closer=" + route.frontier.id());
            }
            double blocks = Math.hypot(HunterCell.x(route.frontier.target()) * 16.0 + 8 - ctx.sensors().x(),
                HunterCell.z(route.frontier.target()) * 16.0 + 8 - ctx.sensors().z());
            reached |= blocks <= ARRIVAL_BLOCKS || closestBlocks < PASSAGE_BLOCKS && blocks > closestBlocks;
            closestBlocks = Math.min(closestBlocks, blocks);
            if (!reached) return new Running("transferring to unvisited branch including backtracking");
            int x = HunterCell.x(route.frontier.target());
            int z = HunterCell.z(route.frontier.target());
            if (!route.runtime.regions().loadAt(x, z)) return new Running("loading frontier region");
            HunterGrid grid = route.runtime.regions().grid();
            if (route.frontier.segment().isEmpty()) {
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
            route.endLineReach();
            if (route.ledger.unseen(route.frontier.id())) route.modernTrail.resumeUnseenEnd(new HunterViewEnd(route.frontier.target(), route.frontier.heading()));
            ctx.progress("hunter frontier reached=" + route.frontier.id());
            route.branchFrontier = route.frontier;
            route.frontier = null;
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
