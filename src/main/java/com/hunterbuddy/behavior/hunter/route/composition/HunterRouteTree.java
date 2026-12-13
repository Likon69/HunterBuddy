package com.hunterbuddy.behavior.hunter.route.composition;

import java.util.function.BooleanSupplier;
import com.hunterbuddy.behavior.hunter.route.lead.HunterLeadCross;
import com.hunterbuddy.behavior.hunter.route.lead.HunterLeadCrossFinished;
import com.hunterbuddy.behavior.hunter.route.lead.HunterLeadCrossGuard;
import com.hunterbuddy.behavior.hunter.route.lead.HunterLeadLevel;
import com.hunterbuddy.behavior.hunter.route.lead.HunterLeadLevelReturn;
import com.hunterbuddy.behavior.hunter.route.lead.HunterLeadReturn;
import com.hunterbuddy.behavior.hunter.route.lead.HunterLeadStackLost;
import com.hunterbuddy.behavior.hunter.route.lead.HunterReleaseLead;
import com.hunterbuddy.behavior.hunter.route.line.HunterResumeLine;
import com.hunterbuddy.behavior.hunter.route.orders.HunterAwaitUserCrossing;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterApproachCrossing;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterNoteApproachFailure;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterChooseNowSkip;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterChooseSkip;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterEndUserCrossingStay;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterQueueOwnPortal;
import com.hunterbuddy.behavior.hunter.crossing.returns.HunterChooseReturn;
import com.hunterbuddy.behavior.hunter.crossing.returns.HunterArrivalPortalKind;
import com.hunterbuddy.behavior.hunter.crossing.returns.HunterSelectArrivalReturn;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirDropTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterBlockedFlightAnchor;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropFlight;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterClearRefusedFlightTarget;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterEscapeReturn;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAwaitKnownField;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAwaitPlayerLeft;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterReturnToAnchor;
import com.hunterbuddy.behavior.hunter.route.branches.HunterChooseFrontier;
import com.hunterbuddy.behavior.hunter.route.branches.HunterDeferFrontier;
import com.hunterbuddy.behavior.hunter.route.branches.HunterDropHighwayBranch;
import com.hunterbuddy.behavior.hunter.route.branches.HunterDropRefusedLeg;
import com.hunterbuddy.behavior.hunter.route.branches.HunterEndBranch;
import com.hunterbuddy.behavior.hunter.route.branches.HunterEndBranchAfterStage;
import com.hunterbuddy.behavior.hunter.route.branches.HunterEndPlace;
import com.hunterbuddy.behavior.hunter.route.branches.HunterGiveUpLostTrail;
import com.hunterbuddy.behavior.hunter.route.branches.HunterInspectStopPoint;
import com.hunterbuddy.behavior.hunter.route.branches.HunterNoteCrossingResult;
import com.hunterbuddy.behavior.hunter.route.branches.HunterNoteStopFailure;
import com.hunterbuddy.behavior.hunter.route.branches.HunterParkBranchForCrossing;
import com.hunterbuddy.behavior.hunter.route.branches.HunterParkBranchForRequest;
import com.hunterbuddy.behavior.hunter.route.branches.HunterRefuseBranchRequest;
import com.hunterbuddy.behavior.hunter.route.branches.HunterTransitToFrontier;
import com.hunterbuddy.behavior.hunter.search.HunterBeginGroupSearch;
import com.hunterbuddy.behavior.hunter.search.HunterSearchRequest;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.following.HunterAdvanceUnseenTrail;
import com.hunterbuddy.behavior.hunter.trail.following.HunterFollowTrail;
import com.hunterbuddy.behavior.hunter.trail.following.HunterReturnToTrail;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterSurfaceExit;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import java.util.ArrayList;
import java.util.List;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.fallback;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.guard;


public final class HunterRouteTree {
    private static final int UNBOUNDED = Integer.MAX_VALUE;
    private static final int NO_TRACE_RETURN_ATTEMPTS = 3;
    private static final int ANCHOR_CONFIRM_TICKS = 100;
    private static final int BLOCKED_ANCHOR_TICKS = 4000;
    private static final int ANCHOR_ROUTE_TICKS = 20;

    private HunterRouteTree() {}

    public static Node build(HunterRoute route) {
        List<Node> decision = new ArrayList<>();
        decision.add(flightPathBlocked(route));
        decision.add(noTraceReturnLost(route));
        decision.add(noTraceReturnDue(route));
        decision.add(learningTheCrossing(route));
        decision.add(lookReturn(route));
        decision.addAll(refusedOrMissing(route));
        decision.addAll(leadCrossing(route));
        decision.add(leadOverResumeLine(route));
        decision.addAll(relocating(route));
        decision.addAll(endingTheTrail(route));
        decision.add(returnAfterLine(route));
        decision.addAll(followingTheTrail(route));
        decision.addAll(choosingTheNextBranch(route));
        return new Timeout(UNBOUNDED, new ReactiveSelector("route-decision", decision.toArray(Node[]::new)));
    }

    public static Node end(HunterRoute route) {
        List<Node> decision = new ArrayList<>();
        decision.add(noTraceReturnLost(route));
        decision.add(noTraceReturnDue(route));
        decision.add(learningTheCrossing(route));
        decision.add(lookReturn(route));
        decision.addAll(refusedOrMissing(route));
        decision.addAll(leadCrossing(route));
        decision.add(leadOverResumeLine(route));
        decision.addAll(relocating(route));
        decision.addAll(endingTheTrail(route));
        decision.addAll(choosingTheNextBranch(route));
        return new Timeout(UNBOUNDED, new ReactiveSelector("end-route-decision", decision.toArray(Node[]::new)));
    }

    private static Node learningTheCrossing(HunterRoute route) {
        return guard("crossing-result-known", route.crossingLearning()::crossingResultKnown, fallback("LEARN", new HunterNoteCrossingResult(route), noteRouteFailure(route, "LEARN")));
    }

    private static List<Node> refusedOrMissing(HunterRoute route) {
        return List.of(
            guard("arrival-hunter-portal", route.session().withoutArea(() -> HunterArrivalPortalKind.returnDue(route)), fallback("ARRIVAL_RETURN",
                new HunterSelectArrivalReturn(route), noteRouteFailure(route, "ARRIVAL_RETURN"))),
            guard("public-leg-refused", route.branch()::publicLegRefused, fallback("ROUTE", new HunterDropRefusedLeg(route), noteRouteFailure(route, "ROUTE"))),
            guard("trail-memory-missing", route::trailMemoryMissing, fallback("ROUTE", endBranch(route, "current trail unavailable", HunterEndPlace.NONE),
                noteRouteFailure(route, "ROUTE"))),
            guard("trace-lost", route.branch()::traceLost, fallback("ROUTE", new HunterGiveUpLostTrail(route), noteRouteFailure(route, "ROUTE"))));
    }

    static Node flightPathBlocked(HunterRoute route) {
        return blockedFlightGuard(route, flightAnchorAttempt(route));
    }

    public static Guard recoverFlightPath(HunterRoute route) {
        return blockedFlightGuard(route, fallback("RECOVER", flightAnchorAttempt(route), noteRouteFailure(route, "RECOVER")));
    }

    private static Node flightAnchorAttempt(HunterRoute route) {
        return new Deferred("blocked-flight-anchor-attempt", () -> new Timeout(BLOCKED_ANCHOR_TICKS, blockedFlightAnchorAttempt(route)));
    }

    private static Guard blockedFlightGuard(HunterRoute route, Node attempt) {
        return new Guard(new Condition("flight-path-blocked", sensors -> {
            return route.flightRecovery().flightTargetRefused(route.movement().flightTarget()) || sensors.gliding() && route.flightRecovery().flightPathBlocked(route.movement().flightTarget());
        }),
            attempt)
            .stayWhile(new Condition("until-flight-path-anchored", sensors -> true));
    }

    private static Node blockedFlightAnchorAttempt(HunterRoute route) {
        if (route.flightRecovery().flightTargetRefused(route.movement().flightTarget())) return flightAnchorFailure(route);
        HunterDropFlight drop = new HunterDropFlight();
        Node attempt = new HunterBlockedFlightAnchor(route, new Sequence("anchor-and-confirm-standing",
            HunterTreeKit.anchorGliding(route, drop), new WaitUntil(new Condition("standing-on-anchor", route.flightRecovery()::anchorStanding), ANCHOR_CONFIRM_TICKS)));
        return fallback("FLIGHT_PATH_ANCHOR", attempt, new Sequence("recover-anchor-then-decide",
            fallback("ANCHOR_RECOVERY", HunterAirDropTree.recover(route, drop, () -> null, () -> null), noteRouteFailure(route, "ANCHOR_RECOVERY")),
            new Deferred("route-after-anchor-failure", () -> new Timeout(ANCHOR_ROUTE_TICKS, flightAnchorFailure(route)))));
    }

    private static Node flightAnchorFailure(HunterRoute route) {
        boolean anchorReturnRequired = (route.branch().following() && (route.session().dimension() == HunterDimension.NETHER
            && route.world().feet().getY() < 64 || route.flightRecovery().flightTargetRefused(route.movement().flightTarget())));
        if (anchorReturnRequired)
            return new HunterClearRefusedFlightTarget(route);
        if (!route.flightRecovery().flightAnchorExhausted()) return noteRouteFailure(route, "FLIGHT_PATH_ANCHOR");
        return new Sequence("reject-flight-target-and-resume-route", fallback("FLIGHT_PATH_ANCHOR_EXIT",
            new Fail(FailureCode.REFUSED, "flight target refused after bounded air anchor attempts"), blockedFlightStageFallback(route)),
            new HunterClearRefusedFlightTarget(route));
    }

    private static Node blockedFlightStageFallback(HunterRoute route) {
        if (route.branch().following()) return new HunterClearRefusedFlightTarget(route);
        if (route.crossingApproach().approachKey() != null) return new HunterNoteApproachFailure(route);
        return route.branch().frontierChosen() ? new HunterDeferFrontier(route) : endBranchAfterStage(route, route.branch().stage());
    }

    private static List<Node> relocating(HunterRoute route) {
        return List.of(
            crossingDueNow(route),
            requestDue(route),
            guard("return-to-known-trail", route.branch()::returnToTrailDue,
                fallback("RETURN_TO_TRAIL", new HunterReturnToTrail(route), noteRouteFailure(route, "RETURN_TO_TRAIL"))),
            guard("anchor-return", route.acquisition()::returningToAnchor, fallback("RETURN", new Timeout(transitionTicks(route),
                new HunterReturnToAnchor(route)), endBranchAfterStage(route, "RETURN"))),
            guard("frontier-chosen", route.branch()::frontierChosen, fallback("TRANSIT", new Deferred("frontier-transit", () -> transitToFrontier(route)),
                new HunterDeferFrontier(route))),
            guard("branch-on-highway", route.branch()::branchOnHighway, fallback("ROUTE", new HunterDropHighwayBranch(route, "branch follows the highway"),
                noteRouteFailure(route, "ROUTE"))),
            inspectStopPoint(route),
            guard("unseen-trail-neighborhood", route.trailObservation()::unseenAdvanceDue, fallback("UNSEEN_ADVANCE",
                new HunterAdvanceUnseenTrail(route), noteRouteFailure(route, "UNSEEN_ADVANCE"))));
    }

    private static List<Node> endingTheTrail(HunterRoute route) {
        return List.of(
            guard("modern-escape-due", route.trailObservation()::modernEscapeDue, fallback("ESCAPE", new Deferred("escape-return", () -> escapeReturn(route)),
                endBranchAfterStage(route, "ESCAPE"))),
            guard("modern-approach-exhausted", route.trailObservation()::modernApproachExhausted, fallback("ROUTE",
                endBranch(route, "modern trail keeps returning toward the highway", HunterEndPlace.TOWARD_HIGHWAY), noteRouteFailure(route, "ROUTE"))),
            guard("modern-only-toward-highway", route.trailObservation()::modernOnlyTowardHighway, fallback("ROUTE",
                endBranch(route, "modern trail only returns toward the highway", HunterEndPlace.TOWARD_HIGHWAY), noteRouteFailure(route, "ROUTE"))),
            guard("trail-end-in-corridor", route.trailObservation()::trailEndInCorridor, fallback("ROUTE",
                new HunterDropHighwayBranch(route, "trail end inside the highway corridor"), noteRouteFailure(route, "ROUTE"))),
            guard("trail-end-seen-ahead", route.trailObservation()::trailEndSeenAhead, fallback("ROUTE",
                endBranch(route, "modern trail end seen ahead", HunterEndPlace.LOST), noteRouteFailure(route, "ROUTE"))),
            guard("modern-lost", route.trailObservation()::modernLost, fallback("ROUTE",
                endBranch(route, "modern trail ends; no known continuation", HunterEndPlace.LOST), noteRouteFailure(route, "ROUTE"))));
    }

    private static List<Node> followingTheTrail(HunterRoute route) {
        return List.of(guard("following", route.branch()::following, fallback("FOLLOW", new Timeout(UNBOUNDED, new HunterFollowTrail(route)),
            endBranchAfterStage(route, "FOLLOW"))));
    }

    private static Node lookReturn(HunterRoute route) {
        return guard("look-return-due", route.session().withoutArea(route.crossingRun()::lookReturnDue), fallback("RETURN_CROSSING", new Sequence("look-return-start",
            new InventoryMilestone("note-look-return", ctx -> route.runtime().log("LOOK_RETURN crossing=" + route.passageZones().openCrossing().id())),
            new HunterChooseReturn(route)), noteRouteFailure(route, "RETURN_CROSSING")));
    }

    private static boolean noTraceReturnWaits(HunterRoute route) {
        return route.session().area() == null && route.acquisition().noTraceReturnPending() && !route.crossingRun().skipSelected() && route.passageZones().openCrossing() != null;
    }

    private static Node noTraceReturnDue(HunterRoute route) {
        return guard("no-trace-return-due", () -> noTraceReturnWaits(route) && !route.crossingRun().crossingHold().held()
            && !route.crossingRun().crossingHold().crossingRefused() && HunterArrivalPortalKind.present(route),
            fallback("RETURN_CROSSING", new Sequence("no-trace-return-start",
                new InventoryMilestone("note-no-trace-return", ctx -> route.runtime().log("NO_TRACE_RETURN crossing=" + route.passageZones().openCrossing().id())),
                new HunterChooseReturn(route)), noteRouteFailure(route, "RETURN_CROSSING")));
    }

    private static String noTraceReturnLostReason(HunterRoute route) {
        if (!noTraceReturnWaits(route)) return null;
        if (route.crossingRun().crossingHold().crossingRefused()) return "return-refused";
        if (route.passageZones().openCrossing().returnAttempts() >= NO_TRACE_RETURN_ATTEMPTS) return "returns-failed";
        return route.world().loadedRadiusOne() && !HunterArrivalPortalKind.present(route) ? "portal-lost" : null;
    }

    private static List<Node> leadCrossing(HunterRoute route) {
        return List.of(
            guard("lead-stack-lost", () -> HunterLeadLevel.stackLost(route), fallback("LEAD_STACK", new HunterLeadStackLost(route), noteRouteFailure(route, "LEAD_STACK"))),
            guard("lead-level-return", route.session().withoutArea(() -> HunterLeadLevel.due(route)), fallback("LEAD_LEVEL", new HunterLeadLevelReturn(route), noteRouteFailure(route, "LEAD_LEVEL"))),
            guard("lead-cross", route.session().withoutArea(() -> HunterLeadCrossGuard.due(route)), fallback("LEAD_CROSS", new HunterLeadCross(route), noteRouteFailure(route, "LEAD_CROSS"))),
            guard("lead-return", route.session().withoutArea(() -> HunterLeadReturn.due(route)), fallback("RETURN_CROSSING", new HunterChooseReturn(route), noteRouteFailure(route, "RETURN_CROSSING"))),
            guard("lead-return-exhausted", route.session().withoutArea(() -> HunterLeadReturn.exhaustedReason(route) != null), fallback("LEAD_RELEASE", new HunterReleaseLead(route), noteRouteFailure(route, "LEAD_RELEASE"))));
    }

    public static Node leadOverResumeLine(HunterRoute route) {
        return guard("lead-over-resume-line", () -> HunterLeadCrossFinished.ofDetour(route), fallback("LEAD_RESUME", new HunterResumeLine(route), noteRouteFailure(route, "LEAD_RESUME")));
    }

    private static Node noTraceReturnLost(HunterRoute route) {
        return guard("no-trace-return-lost", () -> noTraceReturnLostReason(route) != null,
            new InventoryMilestone("no-trace-return-lost", ctx -> {
                route.runtime().log("ARRIVAL_NO_TRACE_RETURN_UNAVAILABLE reason=" + noTraceReturnLostReason(route) + " crossing=" + route.passageZones().openCrossing().id()
                    + " returnAttempts=" + route.passageZones().openCrossing().returnAttempts() + " action=surface-exit-as-before");
                route.acquisition().clearNoTraceReturn();
                var hold = route.crossingRun().crossingHold();
                HunterSurfaceExit.decide(route, HunterSurfaceExit.chosen(hold.lookOnly(), false, hold.stayAfterUserCrossing(), HunterSurfaceExit.Target.BRANCHES), "no-trace-return-lost");
            }));
    }

    private static boolean returnDueAfterLine(HunterRoute route) {
        return route.passageZones().sideEnded() && route.crossingRun().returnCrossingDue();
    }

    private static Node returnAfterLine(HunterRoute route) {
        return guard("return-after-line", route.session().withoutArea(() -> returnDueAfterLine(route)),
            fallback("RETURN_CROSSING", new Sequence("return-after-line-start",
                new InventoryMilestone("note-return-after-line", ctx -> route.runtime().log("RETURN_AFTER_LINE crossing=" + route.passageZones().openCrossing().id())),
                new HunterChooseReturn(route)), noteRouteFailure(route, "RETURN_CROSSING")));
    }

    private static List<Node> choosingTheNextBranch(HunterRoute route) {
        List<Node> choices = new ArrayList<>();
        choices.add(requestUnservable(route));
        choices.addAll(automaticCrossings(route));
        choices.addAll(remainingBranches(route));
        return choices;
    }

    private static List<Node> automaticCrossings(HunterRoute route) {
        return List.of(
            guard("known-field-pending", route.session().withoutArea(route.crossingRun()::knownFieldPending), fallback("ROUTE", new HunterAwaitKnownField(route), noteRouteFailure(route, "ROUTE"))),
            guard("crossing-approach-due", route.session().withoutArea(route.crossingApproach()::crossingApproachDue), fallback("CROSSING", new Deferred("crossing-approach",
                () -> approachCrossing(route)), new HunterNoteApproachFailure(route))),
            guard("user-crossing-stay-over", route.session().withoutArea(route.crossingRun()::userCrossingStayOver), fallback("CROSSING", new HunterEndUserCrossingStay(route),
                noteRouteFailure(route, "CROSSING"))),
            guard("portal-candidate-due", route.session().withoutArea(route.crossingRun()::portalCandidateDue), fallback("CROSSING", new HunterChooseSkip(route), noteRouteFailure(route, "CROSSING"))),
            guard("late-end-due", route.session().withoutArea(route.crossingRun()::lateEndDue), fallback("CROSSING", new HunterChooseSkip(route), noteRouteFailure(route, "CROSSING"))),
            guard("return-crossing-due", route.session().withoutArea(route.crossingRun()::returnCrossingDue), fallback("RETURN_CROSSING", new HunterChooseReturn(route),
                noteRouteFailure(route, "RETURN_CROSSING"))));
    }

    private static List<Node> remainingBranches(HunterRoute route) {
        return List.of(
            guard("crossing-postponed-while-player-near", route.session().withoutArea(route.crossingRun()::crossingWaitsForPlayerToLeave), fallback("ROUTE", new HunterAwaitPlayerLeft(),
                noteRouteFailure(route, "ROUTE"))),
            guard("other-dimension-branches-open", route.session().withoutArea(route.crossingRun()::otherDimensionBranchesOpen), fallback("CROSSING", new HunterQueueOwnPortal(route),
                noteRouteFailure(route, "CROSSING"))),
            guard("user-crossing-awaiting", route.session().withoutArea(route.pilot()::userCrossingAwaiting), fallback("ROUTE", new HunterAwaitUserCrossing(), noteRouteFailure(route, "ROUTE"))),
            guard("frontiers-exhausted-island-known", route.session().withoutArea(() -> exhaustedIsland(route)), fallback("ROUTE",
                new HunterBeginGroupSearch(route, HunterSearchRequest.Reason.EXHAUSTED), noteRouteFailure(route, "ROUTE"))),
            guard("no-branch", route.branch()::noBranch, fallback("SELECT", new Timeout(route.settings().integer("acquire-seconds") * 20,
                new HunterChooseFrontier(route)), noteRouteFailure(route, "SELECT"))));
    }

    private static boolean exhaustedIsland(HunterRoute route) {
        return route.branch().frontiersExhausted() && !route.choice().inaccessibleBranchRemains()
            && route.search().islandKnown(route.session().dimension());
    }

    public static Guard crossingDueNow(HunterRoute route) {
        return crossingDueNow(route, () -> true);
    }

    public static Guard crossingDueNow(HunterRoute route, BooleanSupplier allowed) {
        return new Guard(new Condition("crossing-due-now", sensors -> route.session().area() == null && allowed.getAsBoolean() && route.crossingRun().crossingDueNow()), fallback("CROSSING_NOW", parkThenCross(route),
            noteRouteFailure(route, "CROSSING_NOW"))).stayWhile(new Condition("crossing-not-yet-selected", sensors -> route.session().area() == null && allowed.getAsBoolean() && route.crossingRun().crossingNotSelected()));
    }

    private static Node requestDue(HunterRoute route) {
        return guard("branch-requested", route.requests()::requestDue, fallback("REQUEST", new HunterParkBranchForRequest(route), noteRouteFailure(route, "REQUEST")));
    }

    private static Node requestUnservable(HunterRoute route) {
        return guard("requested-branch-unservable", route.requests()::requestUnservable, fallback("REQUEST", new HunterRefuseBranchRequest(route), noteRouteFailure(route, "REQUEST")));
    }

    private static Node parkThenCross(HunterRoute route) {
        return new Sequence("park-branch-then-cross", new HunterParkBranchForCrossing(route), new HunterChooseNowSkip(route));
    }

    private static Node inspectStopPoint(HunterRoute route) {
        return new Guard(new Condition("stop-point-due", sensors -> route.trailObservation().stopPointDue()), fallback("INSPECT",
            new Timeout(transitionTicks(route), new HunterInspectStopPoint(route)), new HunterNoteStopFailure(route)))
            .stayWhile(new Condition("until-inspection-finished", sensors -> true));
    }

    private static Node transitToFrontier(HunterRoute route) {
        int budget = route.choice().transitBudgetTicks();
        return new Timeout(budget, new HunterTransitToFrontier(route, budget));
    }

    private static Node escapeReturn(HunterRoute route) {
        return new Timeout(route.escapeBudgetTicks(), new HunterEscapeReturn(route));
    }

    private static Node approachCrossing(HunterRoute route) {
        return new Timeout(route.crossingApproach().approachBudgetTicks(), new HunterApproachCrossing(route));
    }

    private static int transitionTicks(HunterRoute route) { return route.settings().integer("transition-seconds") * 20; }

    private static Node endBranch(HunterRoute route, String reason, HunterEndPlace place) { return new HunterEndBranch(route, reason, place); }

    private static Node endBranchAfterStage(HunterRoute route, String stage) { return new HunterEndBranchAfterStage(route, stage); }

    private static Node noteRouteFailure(HunterRoute route, String stage) { return new HunterNoteRouteFailure(route, stage); }
}
