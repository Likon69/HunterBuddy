package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.RecordFailure;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Timeout;
import java.util.function.BooleanSupplier;

public final class HunterRouteTree {
    private HunterRouteTree() {}

    public static Node build(HunterRoute route) {
        int transition = route.settings.integer("transition-seconds") * 20;
        return new Timeout(Integer.MAX_VALUE, new ReactiveSelector("route-decision",
            guard("public-leg-refused", route::publicLegRefused, fallback("ROUTE", new HunterDropRefusedLeg(route), new HunterNoteRouteFailure(route, "ROUTE"))),
            guard("trail-memory-missing", route::trailMemoryMissing, fallback("ROUTE", new HunterEndBranch(route, "current trail unavailable", false, false), new HunterNoteRouteFailure(route, "ROUTE"))),
            guard("trace-lost & recovery-limit", route::lostAtRecoveryLimit, fallback("ROUTE", new HunterGiveUpLostTrail(route), new HunterNoteRouteFailure(route, "ROUTE"))),
            guard("trace-lost", route::traceLost, fallback("ROUTE", new HunterStartRecovery(route), new HunterNoteRouteFailure(route, "ROUTE"))),
            guard("recovery-point-empty", route::recoveryPointEmpty, fallback("ROUTE", new HunterEndBranch(route, "old trail absent at recovery point", false, false), new HunterNoteRouteFailure(route, "ROUTE"))),
            guard("recovering", route::recovering, fallback("RECOVER", new Timeout(transition, new HunterRecoverTrail(route)), new HunterEndBranchAfterStage(route, "RECOVER"))),
            guard("frontier-chosen", route::frontierChosen, fallback("TRANSIT", new Deferred("frontier-transit", () -> {
                int budget = route.transitBudgetTicks();
                return new Timeout(budget, new HunterTransitToFrontier(route, budget));
            }), new HunterDeferFrontier(route))),
            guard("search-proved-end", route::searchProvedEnd, fallback("ROUTE", new HunterEndBranch(route, "no old continuation in fully observed bounded scan", true, true), new HunterNoteRouteFailure(route, "ROUTE"))),
            guard("search-exhausted-first", route::searchRetryDue, fallback("SEARCH_RETRY",
                new Timeout(route.settings.integer("unseen-wait-seconds") * 20, new HunterAwaitUnseenCells(route)), new HunterRetrySearch(route))),
            guard("search-exhausted", route::searchExhausted, fallback("ROUTE", new HunterEndBranch(route, "bounded scan exhausted with unseen cells; endpoint unconfirmed", false, true), new HunterNoteRouteFailure(route, "ROUTE"))),
            guard("searching", route::searching, fallback("SEARCH", new Timeout(transition, new HunterSearchContinuation(route)), new HunterEndBranchAfterStage(route, "SEARCH"))),
            guard("in-gap", route::inGap, fallback("GAP", new Timeout(transition, new HunterCrossGap(route)), new HunterEndBranchAfterStage(route, "GAP"))),
            guard("branch-on-highway", route::branchOnHighway, fallback("ROUTE", new HunterDropHighwayBranch(route), new HunterNoteRouteFailure(route, "ROUTE"))),
            new Guard(new Condition("stop-point-due", sensors -> route.stopPointDue()), fallback("INSPECT",
                new Timeout(transition, new HunterInspectStopPoint(route)), new HunterNoteStopFailure(route)))
                .stayWhile(new Condition("until-inspection-finished", sensors -> true)),
            guard("modern-escape-due", route::modernEscapeDue, fallback("ESCAPE", new Deferred("escape-return", () ->
                new Timeout(route.escapeBudgetTicks(), new HunterEscapeReturn(route))), new HunterEndBranchAfterStage(route, "ESCAPE"))),
            guard("modern-approach-exhausted", route::modernApproachExhausted, fallback("ROUTE",
                new HunterEndBranch(route, "modern trail keeps returning toward the highway", false, false), new HunterNoteRouteFailure(route, "ROUTE"))),
            guard("modern-probe-straight", route::modernProbeStraight, fallback("FOLLOW", new HunterProbeStraight(route), new HunterEndBranchAfterStage(route, "FOLLOW"))),
            guard("modern-probe-away", route::modernProbeAway, fallback("FOLLOW", new HunterProbeAway(route), new HunterEndBranchAfterStage(route, "FOLLOW"))),
            guard("modern-probes-exhausted", route::modernProbesExhausted, fallback("ROUTE", new HunterEndBranch(route, "modern trail only returns toward the highway", false, false), new HunterNoteRouteFailure(route, "ROUTE"))),
            guard("modern-probe-end", route::modernProbeEnd, fallback("FOLLOW", new Timeout(Integer.MAX_VALUE, new HunterProbeEnd(route)), new HunterEndBranchAfterStage(route, "FOLLOW"))),
            guard("modern-lost", route::modernLost, fallback("ROUTE", new HunterEndBranch(route, "modern trail ends; no known continuation", false, true), new HunterNoteRouteFailure(route, "ROUTE"))),
            guard("following", route::following, fallback("FOLLOW", new Timeout(Integer.MAX_VALUE, new HunterFollowTrail(route)), new HunterEndBranchAfterStage(route, "FOLLOW"))),
            guard("known-field-pending", route::knownFieldPending, fallback("ROUTE", new HunterAwaitKnownField(route), new HunterNoteRouteFailure(route, "ROUTE"))),
            guard("crossing-approach-due", route::crossingApproachDue, fallback("CROSSING", new Deferred("crossing-approach", () ->
                new Timeout(route.approachBudgetTicks(), new HunterApproachCrossing(route))), new HunterNoteApproachFailure(route))),
            guard("portal-candidate-due", route::portalCandidateDue,
                fallback("CROSSING", new HunterChooseSkip(route), new HunterNoteRouteFailure(route, "CROSSING"))),
            guard("late-end-due", route::lateEndDue,
                fallback("CROSSING", new HunterChooseSkip(route), new HunterNoteRouteFailure(route, "CROSSING"))),
            guard("return-crossing-due", route::returnCrossingDue,
                fallback("RETURN_CROSSING", new HunterChooseReturn(route), new HunterNoteRouteFailure(route, "RETURN_CROSSING"))),
            guard("frontiers-exhausted", route::frontiersExhausted, fallback("ROUTE", new HunterNoteNothingLeft(route), new HunterNoteRouteFailure(route, "ROUTE"))),
            guard("no-branch", route::noBranch, fallback("SELECT", new Timeout(route.settings.integer("acquire-seconds") * 20,
                new HunterChooseFrontier(route)), new HunterNoteRouteFailure(route, "SELECT")))));
    }

    static Node fallback(String label, Node branch, Node leaf) {
        return new Selector("fallback(" + label + ")", new RecordFailure(HunterRoute.FAILURE, branch), leaf);
    }

    private static Node guard(String name, BooleanSupplier fact, Node child) {
        return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child);
    }
}
