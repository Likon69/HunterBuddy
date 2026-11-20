package com.hunterbuddy.behavior.hunter;

import static com.hunterbuddy.behavior.hunter.HunterTreeKit.fallback;
import static com.hunterbuddy.behavior.hunter.HunterTreeKit.guard;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.Parallel;
import com.hunterbuddy.behavior.nodes.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.RestartPolicy;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Timeout;
import net.minecraft.util.math.BlockPos;

public final class HunterSearchTree {
    private static final int UNBOUNDED = Integer.MAX_VALUE;
    private static final int LOWEST_TARGET_Y = 16;
    private static final int HIGHEST_TARGET_Y = 120;
    private static final int LINE_TERRAIN_CLEARANCE = 16;

    private HunterSearchTree() {}

    public static Node build(HunterRoute route) {
        HunterAirApproach toTarget = new HunterAirApproach(route, () -> targetPoint(route), true);
        HunterAirApproach alongSurvey = new HunterAirApproach(route, () -> route.search.survey.get().end(flightHeight(route)));
        HunterSearchView view = new HunterSearchView(route, toTarget);
        return new Timeout(UNBOUNDED, new ReactiveSelector("group-search",
            staleSearch(route), lineVertex(route, view), reachedTarget(route, view), passedTarget(route, view), flyToTarget(route, toTarget),
            sightedGroup(route), crossedTrail(route), surveyLengthReached(route, view), surveyFlight(route, alongSurvey),
            knownIsland(route), planGroups(route)));
    }

    private static Node staleSearch(HunterRoute route) {
        return guard("stale-search", () -> route.search.stale(route.dimension()),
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
        Node flight = new Timeout(HunterTreeKit.ticks(route.settings.integer("group-flight-seconds")), () -> targetId(route),
            guard("data-flight-line-on-trail", () -> !toTarget.dataSearchOffTrail(),
                new Sequence("aim-then-fly-to-target-carrot-until-reached-guard", new HunterAimAirApproach(toTarget), HunterTravelTree.airborne(route, toTarget))));
        return guard("target-chosen", route.search::targetPresent, fallback("TARGET_FLIGHT", flight,
            HunterTrailFlightTree.failureReaction(route, new HunterRejectTarget(route, "FLIGHT_FAILED"))));
    }

    private static String targetId(HunterRoute route) {
        HunterSearchTarget target = route.search.target.get();
        return target == null ? null : target.id();
    }

    private static Node sightedGroup(HunterRoute route) {
        return guard("survey-sighted-group", route.search::sightedGroup,
            fallback("SURVEY_GROUP", new HunterAdoptSightedGroup(route), noteFailure(route, "SURVEY_GROUP")));
    }

    private static Node crossedTrail(HunterRoute route) {
        return guard("survey-crossed-trail", route.search::sightedTrail,
            fallback("SURVEY_TRAIL", new HunterNoteSurveyEnded(route, HunterNoteSurveyEnded.End.TRAIL), noteFailure(route, "SURVEY_TRAIL")));
    }

    private static Node surveyLengthReached(HunterRoute route, HunterSearchView view) {
        return guard("survey-length-reached", view::surveyLengthReached,
            fallback("SURVEY_LENGTH", new HunterNoteSurveyEnded(route, HunterNoteSurveyEnded.End.LENGTH), noteFailure(route, "SURVEY_LENGTH")));
    }

    private static Node surveyFlight(HunterRoute route, HunterAirApproach alongSurvey) {
        Node flightAndWatch = new Parallel("fly-and-watch-survey", ParallelPolicy.MAIN, RestartPolicy.restart(UNBOUNDED),
            HunterTravelTree.airborne(route, alongSurvey),
            fallback("WATCH_SURVEY", new Timeout(UNBOUNDED, new HunterWatchSurvey(route)), noteFailure(route, "WATCH_SURVEY")));
        Node flight = new Timeout(HunterTreeKit.ticks(route.settings.integer("survey-seconds")),
            new Sequence("aim-then-fly-the-survey-line", new HunterAimAirApproach(alongSurvey), flightAndWatch));
        return guard("surveying", route.search::surveying, fallback("SURVEY_FLIGHT", flight,
            HunterTrailFlightTree.failureReaction(route, surveyFailure(route))));
    }

    private static Node surveyFailure(HunterRoute route) {
        return new Selector("survey-failure", new Sequence("survey-needs-rockets",
            new Condition("flight-budget-short", sensors -> route.flightBudgetShort() && route.regear.needs.triggered()), new HunterRequestRegear(route)),
            new HunterNoteSurveyEnded(route, HunterNoteSurveyEnded.End.FAILED));
    }

    private static Node knownIsland(HunterRoute route) {
        return guard("trail-island-known", () -> route.search.islandKnown(route.dimension()),
            fallback("ISLAND", new HunterChooseIsland(route), noteFailure(route, "ISLAND")));
    }

    private static Node planGroups(HunterRoute route) {
        int planTicks = HunterTreeKit.ticks(route.settings.integer("group-plan-seconds"));
        Node plan = new Selector("groups-else-survey", new Timeout(planTicks, HunterTreeKit.steadyFlight(route, new HunterChooseGroup(route))),
            guard("survey-allowed", () -> !route.search.dataUnavailable(), new HunterBeginSurvey(route)),
            guard("data-search-without-group", route.search::dataUnavailable, new HunterEndDataSearch(route)));
        return guard("search-without-target", route.search::unplanned, fallback("PLAN", plan, noteFailure(route, "PLAN")));
    }

    private static int flightHeight(HunterRoute route) { return Math.clamp(route.player.feet().getY(), LOWEST_TARGET_Y, HIGHEST_TARGET_Y); }

    private static BlockPos targetPoint(HunterRoute route) {
        BlockPos point = route.search.target.get().point(flightHeight(route));
        return overworldLine(route) ? point.withY(overworldLineHeight(route, point)) : point;
    }

    static boolean overworldLine(HunterRoute route) {
        return route.dimension() == HunterDimension.OVERWORLD && route.lineActive();
    }

    static int overworldLineHeight(HunterRoute route, BlockPos point) {
        int terrain = Math.max(route.world.terrainTopY(route.player.feet()), route.world.terrainTopY(point));
        return Math.min(route.world.topY() - 2, Math.max(route.settings.integer("overworld-cruise-y"), terrain + LINE_TERRAIN_CLEARANCE));
    }

    private static Node noteFailure(HunterRoute route, String stage) { return new HunterNoteRouteFailure(route, stage); }
}
