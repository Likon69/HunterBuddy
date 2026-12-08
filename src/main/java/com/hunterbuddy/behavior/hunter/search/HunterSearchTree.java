package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAimAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.following.HunterTrailFlightTree;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterTravelTree;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRequestRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterNoteRouteFailure;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteTree;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.hunter.route.line.HunterAdvanceLine;
import com.hunterbuddy.behavior.hunter.route.line.HunterBeginLead;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.RestartPolicy;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import net.minecraft.util.math.BlockPos;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.fallback;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.guard;


public final class HunterSearchTree {
    private static final int UNBOUNDED = Integer.MAX_VALUE;
    private static final int LOWEST_TARGET_Y = 16;
    private static final int HIGHEST_TARGET_Y = 120;
    private static final int LINE_TERRAIN_CLEARANCE = 16;

    private HunterSearchTree() {}

    public static Node build(HunterRoute route) {
        HunterAirApproach toTarget = new HunterAirApproach(route, () -> targetPoint(route), true);
        HunterSearchView view = new HunterSearchView(route, toTarget);
        return new Timeout(UNBOUNDED, new ReactiveSelector("group-search",
            leadBegin(route), HunterRouteTree.leadOverResumeLine(route), staleSearch(route), lineVertex(route, view), reachedTarget(route, view), passedTarget(route, view), flyToTarget(route, toTarget),
            knownIsland(route), planTarget(route)));
    }

    private static Node leadBegin(HunterRoute route) {
        return guard("lead-requested", route.lineRun().detour()::requested, fallback("LEAD_BEGIN", new HunterBeginLead(route), noteFailure(route, "LEAD_BEGIN")));
    }

    private static Node staleSearch(HunterRoute route) {
        return guard("stale-search", () -> route.search().stale(route.session().dimension()),
            fallback("SEARCH_CLEAR", new HunterClearSearch(route), noteFailure(route, "SEARCH_CLEAR")));
    }

    private static Node lineVertex(HunterRoute route, HunterSearchView view) {
        return new Guard(new Condition("line-vertex-reached", view::lineVertexReached),
            fallback("LINE_STEP", new HunterAdvanceLine(route), noteFailure(route, "LINE_STEP")));
    }

    private static Node reachedTarget(HunterRoute route, HunterSearchView view) {
        return guard("target-reached", view::targetReached,
            fallback("TARGET_REACHED", new HunterNoteTargetReached(route), noteFailure(route, "TARGET_REACHED")));
    }

    private static Node passedTarget(HunterRoute route, HunterSearchView view) {
        return new Guard(new Condition("target-passed", view::targetPassed),
            fallback("TARGET_PASSED", new HunterRejectTarget(route, "PASSED"), noteFailure(route, "TARGET_PASSED")));
    }

    private static Node flyToTarget(HunterRoute route, HunterAirApproach toTarget) {
        Node flight = new Timeout(HunterTreeKit.ticks(route.settings().integer("group-flight-seconds")), () -> targetId(route),
            guard("data-flight-line-on-trail", () -> !toTarget.dataSearchOffTrail(),
                new Sequence("aim-then-fly-to-target-carrot-until-reached-guard", new HunterAimAirApproach(toTarget), HunterTravelTree.airborne(route, toTarget))));
        return guard("target-chosen", route.search()::targetPresent, fallback("TARGET_FLIGHT", flight,
            HunterTrailFlightTree.failureReaction(route, new HunterRejectTarget(route, "FLIGHT_FAILED"))));
    }

    private static String targetId(HunterRoute route) {
        HunterSearchTarget target = route.search().target();
        return target == null ? null : target.id();
    }

    private static Node knownIsland(HunterRoute route) {
        return guard("trail-island-known", () -> route.search().islandChoosable(route.session().dimension()),
            fallback("ISLAND", new HunterChooseIsland(route), noteFailure(route, "ISLAND")));
    }

    private static Node planTarget(HunterRoute route) {
        Node plan = new Selector("nearest-branch-else-end", new Timeout(HunterTreeKit.ticks(route.settings().integer("group-plan-seconds")),
            HunterTreeKit.steadyFlight(route, new HunterChooseNearestBranch(route))), new HunterEndDataSearch(route));
        return guard("search-without-target", route.search()::unplanned, fallback("PLAN", plan, noteFailure(route, "PLAN")));
    }

    private static int flightHeight(HunterRoute route) { return Math.clamp(route.player().feet().getY(), LOWEST_TARGET_Y, HIGHEST_TARGET_Y); }

    private static BlockPos targetPoint(HunterRoute route) {
        BlockPos point = route.search().target().point(flightHeight(route));
        return overworldLine(route) ? point.withY(overworldLineHeight(route, point)) : point;
    }

    public static boolean overworldLine(HunterRoute route) {
        return route.session().dimension() == HunterDimension.OVERWORLD && route.lineRun().lineActive();
    }

    public static int overworldLineHeight(HunterRoute route, BlockPos point) {
        int terrain = Math.max(route.world().terrainTopY(route.player().feet()), route.world().terrainTopY(point));
        return Math.min(route.world().topY() - 2, Math.max(route.settings().integer("overworld-cruise-y"), terrain + LINE_TERRAIN_CLEARANCE));
    }

    private static Node noteFailure(HunterRoute route, String stage) { return new HunterNoteRouteFailure(route, stage); }
}
