package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterEnterViewBranch;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingFailures;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterSkipCrossingTree;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterSurfaceExit;
import com.hunterbuddy.behavior.hunter.crossing.returns.HunterArrivalObsidian;
import com.hunterbuddy.behavior.hunter.crossing.returns.HunterAwaitArrivalObsidian;
import com.hunterbuddy.behavior.hunter.crossing.returns.HunterReturnCrossingTree;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterTraceBranch;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterTraceSkipEligibility;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAimAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.following.HunterTrailFlightTree;
import com.hunterbuddy.behavior.hunter.flight.lava.HunterLavaEscapeTree;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterNoteLavaCaughtCut;
import com.hunterbuddy.behavior.hunter.flight.lava.HunterLavaFallTree;
import com.hunterbuddy.behavior.hunter.flight.lava.HunterNoteLavaEscapeFailed;
import com.hunterbuddy.behavior.hunter.flight.lava.HunterWatchLava;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterRetreatTree;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterTravelTree;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterObserveActivity;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterWatchSetbacks;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterWriteUnexplored;
import com.hunterbuddy.behavior.hunter.memory.session.HunterPersistPilotState;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRestorePilotState;
import com.hunterbuddy.behavior.hunter.perception.chunks.HunterOwnBlocks;
import com.hunterbuddy.behavior.hunter.regear.recovery.HunterNoteCleanupFailure;
import com.hunterbuddy.behavior.hunter.regear.recovery.HunterRegearCleanupTree;
import com.hunterbuddy.behavior.hunter.regear.session.HunterNoteRegearFailure;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegearTree;
import com.hunterbuddy.behavior.hunter.regear.site.HunterBoxTree;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearAirTree;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAcquireTrail;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterEndWhenNothingToAcquire;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterArmAnchorReturn;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterNoteAcquisitionFailure;
import com.hunterbuddy.behavior.hunter.route.branches.HunterEndBranch;
import com.hunterbuddy.behavior.hunter.route.branches.HunterEndPlace;
import com.hunterbuddy.behavior.hunter.route.branches.HunterResumeBranch;
import com.hunterbuddy.behavior.hunter.route.orders.HunterAwaitLandingFloor;
import com.hunterbuddy.behavior.hunter.route.orders.HunterClearMapSelection;
import com.hunterbuddy.behavior.hunter.route.orders.HunterFinishDirectLanding;
import com.hunterbuddy.behavior.hunter.route.orders.HunterAutoReconnect;
import com.hunterbuddy.behavior.hunter.route.orders.HunterLandThenStop;
import com.hunterbuddy.behavior.hunter.route.orders.HunterRequireLandedDry;
import com.hunterbuddy.behavior.hunter.route.orders.HunterLandingFloorSearch;
import com.hunterbuddy.behavior.hunter.route.orders.HunterLandingSite;
import com.hunterbuddy.behavior.hunter.route.orders.HunterLandingTree;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.orders.HunterOrderedBranchEntry;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.route.orders.HunterReachOrderPoint;
import com.hunterbuddy.behavior.hunter.route.resume.HunterResumeOutcome;
import com.hunterbuddy.behavior.hunter.route.orders.HunterRefuseOrderFlight;
import com.hunterbuddy.behavior.hunter.route.orders.HunterTakeLandOrder;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionTree;
import com.hunterbuddy.behavior.hunter.search.HunterBeginGroupSearch;
import com.hunterbuddy.behavior.hunter.search.HunterSearchRequest;
import com.hunterbuddy.behavior.hunter.search.HunterSearchTree;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.RestartPolicy;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.recovery.StopBot;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import java.util.ArrayList;
import java.util.List;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import java.util.function.BooleanSupplier;
import com.hunterbuddy.behavior.hunter.route.lead.HunterLeadCrossFinished;
import com.hunterbuddy.behavior.hunter.route.lead.HunterLeadLevel;
import com.hunterbuddy.behavior.hunter.route.lead.HunterLeadLevelReturn;
import com.hunterbuddy.behavior.hunter.route.lead.HunterLeadStackLost;
import com.hunterbuddy.behavior.hunter.route.lead.HunterRefollowLead;
import com.hunterbuddy.behavior.hunter.route.line.HunterResumeLine;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.guard;

public final class HunterPilotTree {
    private static final int AREA_LANDING_SECONDS = 60;
    private static final int BLOCKS_PER_CHUNK = 16;
    private static final String XAERO_MESSAGE = "XaeroPlus Palette New Chunks must be enabled and saved to disk";
    private static final String ROOF_MESSAGE = "Nether under-roof autopilot requires the native Baritone elytra process";
    private static final String CHESTPLATE_MESSAGE = "no chestplate while gliding";

    private HunterPilotTree() {}

    private record Refusal(String label, String stopName, String reportName, String reportLabel, String message) {}

    public static Node build(HunterRoute route) {
        HunterRouteRuntime runtime = route.runtime();
        runtime.found().follow(() -> route.session().dimension() == runtime.world().dimension() ? route.branch().segment() : null, () -> route.session().stateRestored());
        runtime.found().ignore(new HunterOwnBlocks(route)::contains);
        return new Timeout(Integer.MAX_VALUE, pilotTasks(route));
    }

    private record Emergencies(Node rescue, Node fall, Node escape) {
        String activeReason() {
            if (rescue.active()) return "fall-rescue";
            if (fall.active()) return "lava-fall";
            return escape.active() ? "lava-escape" : null;
        }
    }

    private static Node decide(HunterRoute route, Emergencies emergencies) {
        return new ReactiveSelector("hunter-pilot-decision",
            emergencies.rescue(),
            emergencies.fall(),
            emergencies.escape(),
            refusedAreaResume(route),
            landAndStop(route),
            landOnOrder(route),
            resumeLandThenContinue(route),
            resumeLandThenStop(route),
            resumeStopWithoutLanding(route),
            forgetMissedBox(route),
            refuseWhen("palette-new-chunks-disabled", route.acquisition()::paletteChunksDisabled, route, new Refusal("REFUSE_XAERO",
                "refuse-xaero-and-stop", "finish-xaero-refusal-report", "REFUSE_XAERO_REPORT", XAERO_MESSAGE)),
            refuseWhen("nether-roof-unsupported", route.movement()::netherRoofUnsupported, route, new Refusal("REFUSE_PILOT",
                "refuse-pilot-and-stop", "finish-refusal-report", "REFUSE", ROOF_MESSAGE)),
            refuseWhen("gliding-without-chestplate", route.regear().triggers()::glidingWithoutChestplate, route, new Refusal("REFUSE_NO_CHESTPLATE",
                "refuse-no-chestplate-and-stop", "finish-no-chestplate-report", "REFUSE_CHESTPLATE", CHESTPLATE_MESSAGE)),
            restoreState(route),
            HunterSelectionTree.orders(route),
            HunterSelectionTree.crossOrders(route),
            endRun(route),
            crossAndEnd(route),
            HunterSurfaceExit.build(route),
            HunterSelectionTree.holdCrossOrderForRegear(route),
            regear(route),
            awaitArrivalObsidian(route),
            HunterSelectionTree.build(route),
            flyToOrderPoint(route),
            resumeSuspended(route),
            refollowLead(route),
            leadStackLost(route),
            leadLevelReturn(route),
            leadLineToResume(route),
            searchForGroups(route),
            relaunchWhenStalled(route),
            enterViewBranch(route),
            flyTrail(route),
            acquireTrail(route));
    }

    private static Node enterViewBranch(HunterRoute route) {
        return HunterTreeKit.guard("view-start-entry", () -> route.acquisition().viewStart()
            && HunterOrderedBranchEntry.available(route, HunterCell.key(route.navigation().x(), route.navigation().z())),
            HunterTreeKit.fallback("VIEW_BRANCH_ENTRY", new Timeout(Integer.MAX_VALUE, new HunterEnterViewBranch(route)), new HunterNoteRouteFailure(route, "VIEW_BRANCH_ENTRY")));
    }

    private static Node awaitArrivalObsidian(HunterRoute route) {
        var hold = route.crossingRun().crossingHold();
        return guard("arrival-footing-needs-obsidian", () -> hold.awaitingArrivalObsidian() || HunterArrivalObsidian.mustWait(route), new HunterAwaitArrivalObsidian(route));
    }

    private static Node fallingTowardLava(HunterRoute route) {
        return new Guard(new Condition("falling-toward-lava", sensors -> lavaFallDue(route.lava().fallingTowardLava(sensors), route, sensors, System.currentTimeMillis())),
            HunterTreeKit.fallback("LAVA_FALL", new Sequence("note-cut-then-catch", new HunterNoteLavaCaughtCut(route), HunterLavaFallTree.build(route)),
                new HunterNoteRouteFailure(route, "LAVA_FALL")))
            .stayWhile(new Condition("until-lava-catch-finished", route.lava()::outOfLava));
    }

    static boolean lavaFallDue(boolean fallingTowardLava, HunterRoute route, Sensors sensors, long nowMs) {
        return fallingTowardLava && !route.crossingRun().plannedFallInProgress(sensors, nowMs)
            && !regearDropClearOfLava(HunterFallRescue.regearAnchorAwaited(route, sensors, nowMs) || HunterFallRescue.steadyAnchorAwaited(route, sensors, nowMs),
                () -> HunterGroundBelow.safeDuringFall(route.world(), sensors, route.settings().integer("lava-anchor-margin")));
    }

    static boolean regearDropClearOfLava(boolean anchorAwaited, BooleanSupplier marginHolds) { return anchorAwaited && marginHolds.getAsBoolean(); }

    private static Node escapeLava(HunterRoute route) {
        return new Guard(new Condition("in-lava", route.lava()::escapeWanted), HunterTreeKit.fallback("LAVA_ESCAPE",
            HunterLavaEscapeTree.build(route), noteLavaEscapeFailure(route)))
            .stayWhile(new Condition("until-standing-dry", sensors -> !route.lava().standingDry(sensors)));
    }

    private static Node refusedAreaResume(HunterRoute route) {
        return guard("area-resume-refused", () -> HunterResumeOutcome.is(HunterResumeOutcome.Mode.AREA_REFUSED),
            new Sequence("land-and-disconnect-after-area-refusal",
                new Selector("try-landing-after-area-refusal",
                    new Timeout(HunterTreeKit.ticks(AREA_LANDING_SECONDS), HunterLandThenStop.build(route, new Succeed())),
                    new InventoryMilestone("log-area-resume-landing-failure", ctx -> route.runtime().log("END_ACTION forced=disconnect reason=area-resume-landing-failed")),
                    new Succeed()),
                new Selector("clear-area-reconnect-if-available",
                    new InventoryMilestone("forget-area-reconnect-server", ctx -> HunterAutoReconnect.forget(route)), new Succeed()),
                StopBot.disconnecting(ExitReason.STOPPED, ctx -> "Area resume refused: " + HunterResumeOutcome.reason())));
    }

    private static Node resumeLandThenContinue(HunterRoute route) {
        return resumeGuard("resume-land-then-continue", HunterResumeOutcome.Mode.RECOVER, "RESUME_RECOVER", landingThen(route, new HunterFinishResumeRecovery(route)), route);
    }

    private static Node resumeLandThenStop(HunterRoute route) {
        return resumeGuard("resume-land-then-stop", HunterResumeOutcome.Mode.STOP, "RESUME_LAND", landingThen(route, resumeEndRun(route, false)), route);
    }

    private static Node resumeStopWithoutLanding(HunterRoute route) {
        return resumeGuard("resume-stop-without-landing", HunterResumeOutcome.Mode.ABANDONED, "RESUME_STOP", resumeEndRun(route, true), route);
    }

    private static Node resumeGuard(String name, HunterResumeOutcome.Mode mode, String label, Node branch, HunterRoute route) {
        return new Guard(new Condition(name, sensors -> HunterResumeOutcome.is(mode)), HunterTreeKit.fallback(label, branch, new HunterNoteRouteFailure(route, label)));
    }

    private static Node landingThen(HunterRoute route, Node next) {
        return new Selector("resume-landing-attempt", HunterLandThenStop.build(route, next), new HunterNoteResumeLandingFailure(route));
    }

    private static Node resumeEndRun(HunterRoute route, boolean supportRequired) {
        List<Node> steps = new ArrayList<>();
        steps.addAll(List.of(resumeCleanup(route), writeUnexplored(route)));
        if (supportRequired) steps.add(new HunterRequireSupportBeforeStop(route));
        steps.addAll(List.of(new HunterNoteResumeEnd(route), reportEnd(route)));
        if (supportRequired) steps.add(new HunterRequireSupportBeforeStop(route));
        steps.add(StopBot.withReason(ExitReason.STOPPED, ctx -> "Resumed after disconnection: " + HunterResumeOutcome.reason()));
        return new Sequence("resume-end-run", steps.toArray(Node[]::new));
    }

    private static Node resumeCleanup(HunterRoute route) {
        return HunterTreeKit.fallback("RESUME_CLEANUP", new Deferred("resume-cleanup", () ->
                new Timeout(HunterTreeKit.regearTicks(route), HunterRegearCleanupTree.inPlace(route))),
            new HunterNoteCleanupFailure(route, "RESUME"));
    }

    private static Node landAndStop(HunterRoute route) {
        return guard("land-order-in-overworld", () -> overworldLandOrderPending(route),
            HunterTreeKit.fallback("LAND_STOP", new Sequence("anchor-land-and-stop", HunterTreeKit.anchorIfGliding(route),
                HunterLandThenStop.build(route, takeLandThenStop(route, new HunterClearMapSelection(route, "land-order")))),
                new HunterNoteRouteFailure(route, "LAND_STOP")));
    }

    private static boolean overworldLandOrderPending(HunterRoute route) {
        return HunterMapOrders.landPending(route.runtime().world().server()) && !route.pilot().directOrderLanding()
            && route.session().dimension() == HunterDimension.OVERWORLD;
    }

    private static Node takeLandThenStop(HunterRoute route, Node... beforeStop) {
        List<Node> steps = new ArrayList<>();
        steps.add(new HunterTakeLandOrder(route));
        steps.addAll(List.of(beforeStop));
        steps.add(StopBot.withReason(ExitReason.STOPPED, ctx -> "land order"));
        return new Sequence("take-land-order-and-stop", steps.toArray(Node[]::new));
    }

    private static Node landOnOrder(HunterRoute route) {
        HunterLandingSite site = new HunterLandingSite(route, () -> HunterMapOrders.landPending(route.runtime().world().server()) || route.pilot().directOrderLanding(),
            () -> route.pilot().directOrderLanding() ? route.navigation().point(route.pilot().directOrderCell(), route.player().feet().getY()) : route.player().feet(),
            () -> route.pilot().refuseDirectLanding("no dry floor in the loaded area"),
            () -> route.pilot().directOrderLanding() || route.world().client().player.isFallFlying() ? route.player().viewDistance() * BLOCKS_PER_CHUNK : HunterLandingFloorSearch.RADIUS);
        return new Guard(new Condition("land-ordered", site::ready), HunterTreeKit.fallback("LAND",
            new Sequence("land-and-finish", new HunterAwaitLandingFloor(site), HunterLandingTree.flyDownIfGliding(route, site), HunterLandThenStop.landedDry(route),
                new Selector("finish-fly-here-or-stop", new Sequence("finish-fly-here", new Condition("fly-here-landing", sensors -> route.pilot().directOrderLanding()),
                    new HunterFinishDirectLanding(route)),
                    takeLandThenStop(route))),
            new HunterNoteRouteFailure(route, "LAND")));
    }

    private static Node forgetMissedBox(HunterRoute route) {
        return new Guard(new Condition("missed-box-cleanup-first", sensors -> route.regear().boxMissed()),
            HunterTreeKit.fallback("BOX_MISSED", HunterBoxTree.forget(route), new HunterNoteRegearFailure(route, "note-box-cleanup-failure", "BOX_MISSED")))
            .stayWhile(new Condition("until-missed-box-forgotten", sensors -> true));
    }

    private static Node refuseWhen(String name, BooleanSupplier fact, HunterRoute route, Refusal refusal) {
        return guard(name, fact, HunterTreeKit.fallback(refusal.label(), refuseAndStop(route, refusal), new HunterNoteRouteFailure(route, refusal.label())));
    }

    private static Node relaunchWhenStalled(HunterRoute route) {
        return guard("trail-follower-stalled", route::followerStalled, HunterTreeKit.fallback("STALL", relaunchAfterStall(route), new HunterNoteRouteFailure(route, "STALL")));
    }

    private static Node restoreState(HunterRoute route) {
        return guard("pilot-state-pending", route.session()::pilotStatePending, HunterTreeKit.fallback("RESTORE",
            new Timeout(Integer.MAX_VALUE, HunterTreeKit.steadyFlight(route, new HunterRestorePilotState(route))), new HunterNoteRouteFailure(route, "RESTORE")));
    }

    private static Node endRun(HunterRoute route) {
        return guard("end-reached", () -> route.runState().endReached() && !HunterResumeOutcome.active(), HunterTreeKit.fallback("END_ACTION", reportEndAndStop(route),
            new HunterNoteRouteFailure(route, "END_ACTION")));
    }

    private static Node cleanupBeforeEnd(HunterRoute route) {
        return new Selector("finish-regear-cleanup", new Sequence("cleanup-before-end",
            new Condition("regear-cleanup-needed", sensors -> route.regear().cleanupNeeded()),
            runRegearCleanup(route)), new Succeed());
    }

    private static Node writeUnexplored(HunterRoute route) {
        return new Selector("finish-unexplored-file",
            HunterTreeKit.fallback("UNEXPLORED", new HunterWriteUnexplored(route), new HunterNoteRouteFailure(route, "UNEXPLORED")), new Succeed());
    }

    private static Node reportEnd(HunterRoute route) {
        return new Selector("finish-end-report",
            HunterTreeKit.fallback("END", new HunterReportEnd(route), new HunterNoteRouteFailure(route, "END")), new Succeed());
    }

    private static Node retreatWhenFound(HunterRoute route) {
        return new Selector("finish-found-retreat", new Sequence("found-retreat",
            new Condition("found-end", sensors -> route.runState().foundEnd()),
            retreatOutOfSight(route)), new Succeed());
    }

    private static Node finishEndAction(HunterRoute route) {
        return new Selector("end-landing",
            guard("return-impossible-end", route.runState()::returnImpossible, HunterLandThenStop.buildForImpossibleReturn(route, endAction(route), disconnectAfloat(route))),
            guard("other-end", route.runState()::ordinaryEnd, HunterLandThenStop.build(route, endAction(route))),
            guard("area-end", route.runState()::areaEnded, areaLanding(route)));
    }

    private static Node areaLanding(HunterRoute route) {
        return new Selector("area-landing",
            new Sequence("area-already-safely-landed",
                new Condition("dry-ground", sensors -> HunterRequireLandedDry.notLanded(route, sensors) == null), endAction(route)),
            new Timeout(HunterTreeKit.ticks(AREA_LANDING_SECONDS), HunterLandThenStop.build(route, endAction(route))),
            new Sequence("area-landing-failed",
                new InventoryMilestone("log-failed-landing", ctx -> route.runtime().log("END_ACTION forced=disconnect reason=area-landing-failed")),
                new InventoryMilestone("forget-auto-reconnect-server", ctx -> HunterAutoReconnect.forget(route)),
                StopBot.disconnecting(ExitReason.COMPLETED, ctx -> "area landing failed")));
    }

    private static Node disconnectAfloat(HunterRoute route) {
        return new Sequence("forced-disconnect-afloat",
            new InventoryMilestone("log-forced-disconnect", ctx -> route.runtime().log("END_ACTION forced=disconnect reason=afloat")),
            new InventoryMilestone("forget-auto-reconnect-server", ctx -> HunterAutoReconnect.forget(route)),
            StopBot.disconnecting(ExitReason.COMPLETED, ctx -> route.runState().end().reason()));
    }

    private static Node endAction(HunterRoute route) {
        return new Selector("end-action", new Sequence("disconnect-at-end",
            new Condition("end-action-disconnect", sensors -> route.runState().endActionDisconnect()),
            StopBot.disconnecting(ExitReason.COMPLETED, ctx -> route.runState().end().reason())),
            StopBot.withReason(ExitReason.COMPLETED, ctx -> route.runState().end().reason()));
    }

    private static Node crossAndEnd(HunterRoute route) {
        return guard("skip-selected", route.session().withoutArea(route.crossingRun()::skipSelected), HunterTreeKit.fallback("CROSSING",
            crossingAndEnd(route),
            HunterCrossingFailures.end(route)));
    }

    private static Node regear(HunterRoute route) {
        return new Guard(new Condition("regear-needed", sensors -> route.regear().needed()), HunterTreeKit.fallback("REGEAR",
            new Deferred("regear", () -> HunterRegearTree.build(route)),
            recoverBeforeRegearFailure(route)))
            .stayWhile(new Condition("until-finished", sensors -> true));
    }

    private static Node flyToOrderPoint(HunterRoute route) {
        HunterAirApproach approach = new HunterAirApproach(route, () -> route.navigation().point(route.pilot().directOrderCell(), route.player().feet().getY()));
        return guard("direct-order-active", () -> route.pilot().directOrderActive() && !route.pilot().directOrderLanding(),
            new Parallel("direct-order-straight-flight", ParallelPolicy.MAIN, RestartPolicy.restart(Integer.MAX_VALUE),
                HunterTreeKit.fallback("DIRECT_ORDER", new HunterReachOrderPoint(route, approach), new HunterNoteRouteFailure(route, "DIRECT_ORDER")),
                HunterTreeKit.fallback("DIRECT_ORDER_FLIGHT", new Sequence("aim-then-fly-to-order-point", new HunterAimAirApproach(approach),
                    HunterTravelTree.airborne(route, approach)), new HunterRefuseOrderFlight(route))));
    }

    private static Node resumeSuspended(HunterRoute route) {
        return guard("branch-suspended-and-resumable", route.branchControl()::resumableAfterMissingData,
            HunterTreeKit.fallback("RESUME", new HunterResumeBranch(route), new HunterNoteRouteFailure(route, "RESUME")));
    }

    private static Node refollowLead(HunterRoute route) {
        return guard("lead-refollow", () -> HunterRefollowLead.due(route),
            HunterTreeKit.fallback("LEAD_REFOLLOW", new HunterRefollowLead(route), new HunterNoteRouteFailure(route, "LEAD_REFOLLOW")));
    }

    private static Node leadStackLost(HunterRoute route) {
        return guard("lead-stack-lost", () -> HunterLeadLevel.stackLost(route),
            HunterTreeKit.fallback("LEAD_STACK", new HunterLeadStackLost(route), new HunterNoteRouteFailure(route, "LEAD_STACK")));
    }

    private static Node leadLevelReturn(HunterRoute route) {
        return guard("lead-level-return", route.session().withoutArea(() -> HunterLeadLevel.due(route)),
            HunterTreeKit.fallback("LEAD_LEVEL", new HunterLeadLevelReturn(route), new HunterNoteRouteFailure(route, "LEAD_LEVEL")));
    }

    private static Node leadLineToResume(HunterRoute route) {
        return guard("lead-line-to-resume", () -> HunterLeadCrossFinished.lineToResume(route),
            HunterTreeKit.fallback("LEAD_RESUME", new HunterResumeLine(route), new HunterNoteRouteFailure(route, "LEAD_RESUME")));
    }

    private static Node searchForGroups(HunterRoute route) {
        return guard("group-search-active", route.session().withoutArea(route.search()::active),
            HunterTreeKit.fallback("SEARCH", HunterSearchTree.build(route), new HunterNoteRouteFailure(route, "SEARCH")));
    }

    private static Node flyTrail(HunterRoute route) {
        return guard("trail-acquired", route.acquisition()::trailAcquired,
            HunterTreeKit.fallback("FLIGHT", HunterTrailFlightTree.build(route), new HunterNoteRouteFailure(route, "FLIGHT")));
    }

    private static Node acquireTrail(HunterRoute route) {
        return guard("no-trail-yet", route.acquisition()::noTrailYet, HunterTreeKit.fallback("ACQUIRE", acquire(route), noTrailAtStart(route)));
    }

    private static Node acquire(HunterRoute route) {
        return new Timeout(HunterAcquireTrail.budgetTicks(route), HunterTreeKit.steadyFlight(route, new HunterAcquireTrail(route), route.acquisition()::waitingForFrontiers));
    }

    private static Node noTrailAtStart(HunterRoute route) {
        return new Selector("acquisition-failure", returnToSavedAnchor(route),
            searchWithoutSavedTrail(route),
            new HunterEndWhenNothingToAcquire(route),
            new HunterNoteRouteFailure(route, "ACQUIRE"));
    }

    private static Node pilotTasks(HunterRoute route) {
        Emergencies emergencies = new Emergencies(HunterFallRescue.guard(route), fallingTowardLava(route), escapeLava(route));
        Node decision = decide(route, emergencies);
        return new Parallel("hunter-pilot", ParallelPolicy.MAIN, RestartPolicy.restart(Integer.MAX_VALUE),
            decision,
            HunterTreeKit.fallback("TRACE_BRANCH", new HunterTraceBranch(decision, route.runtime()::log, route.session(), emergencies::activeReason), new HunterNoteRouteFailure(route, "TRACE_BRANCH")),
            HunterTreeKit.fallback("TRACE_SKIP", new HunterTraceSkipEligibility(route), new HunterNoteRouteFailure(route, "TRACE_SKIP")),
            HunterTreeKit.fallback("PERCEIVE", new HunterPerceive(route), new HunterNoteRouteFailure(route, "PERCEIVE")),
            HunterTreeKit.fallback("FOUND", new HunterNoteFound(route), new HunterNoteRouteFailure(route, "FOUND")),
            HunterTreeKit.fallback("BUDGET", new HunterNoteBudgetSpent(route), new HunterNoteRouteFailure(route, "BUDGET")),
            HunterTreeKit.fallback("PERSIST", new HunterPersistPilotState(route), new HunterNoteRouteFailure(route, "PERSIST")),
            HunterTreeKit.fallback("LAVA_WATCH", new HunterWatchLava(route), new HunterNoteRouteFailure(route, "LAVA_WATCH")),
            HunterTreeKit.fallback("SETBACK_WATCH", new HunterWatchSetbacks(route), new HunterNoteRouteFailure(route, "SETBACK_WATCH")),
            HunterTreeKit.fallback("ACTIVITY", new HunterObserveActivity(route), new HunterNoteRouteFailure(route, "ACTIVITY")));
    }

    private static Node noteLavaEscapeFailure(HunterRoute route) {
        return new Sequence("note-failure-then-move", new HunterNoteLavaEscapeFailed(route), HunterLavaEscapeTree.moveBeforeRetry(route));
    }

    private static Node refuseAndStop(HunterRoute route, Refusal refusal) {
        return new Sequence(refusal.stopName(),
            reportRefusal(route, refusal),
            HunterTreeKit.anchorIfGliding(route), HunterLandThenStop.build(route, StopBot.withReason(ExitReason.STOPPED, ctx -> route.runState().result())));
    }

    private static Node reportRefusal(HunterRoute route, Refusal refusal) {
        return new Selector(refusal.reportName(), HunterTreeKit.fallback(refusal.reportLabel(), new HunterRefusePilot(route, refusal.message()),
                new HunterNoteRouteFailure(route, refusal.reportLabel())), new Succeed());
    }

    private static Node endStalledBranch(HunterRoute route) {
        return new Sequence("end-the-current-branch", new Condition("branch-present", sensors -> route.branch().branchPresent()),
            new HunterEndBranch(route, "stalled at course end", HunterEndPlace.STALLED));
    }

    private static Node endBranchOrSearch(HunterRoute route) {
        return new Selector("end-the-branch-or-search", endStalledBranch(route), new Sequence("search-known-islands",
            new Condition("island-known", sensors -> route.session().area() == null && route.search().islandKnown(route.session().dimension())),
            new HunterBeginGroupSearch(route, HunterSearchRequest.Reason.EXHAUSTED)));
    }

    private static Node relaunchAfterStall(HunterRoute route) {
        return new Sequence("relaunch-after-stall",
            new HunterNoteStallRelaunch(route),
            endBranchOrSearch(route));
    }

    private static Node reportEndAndStop(HunterRoute route) {
        return new Sequence("report-end-and-stop",
            cleanupBeforeEnd(route), writeUnexplored(route), reportEnd(route), retreatWhenFound(route), HunterTreeKit.anchorIfGliding(route), finishEndAction(route));
    }

    private static Node runRegearCleanup(HunterRoute route) {
        return HunterTreeKit.fallback("REGEAR_CLEANUP", new Deferred("cleanup-regear", () ->
                new Timeout(HunterTreeKit.regearTicks(route), HunterRegearCleanupTree.build(route))),
            new HunterNoteCleanupFailure(route, "UNIT"));
    }

    private static Node retreatOutOfSight(HunterRoute route) {
        return HunterTreeKit.fallback("RETREAT", new Deferred("retreat-out-of-sight", () -> HunterRetreatTree.build(route)),
            new HunterNoteRouteFailure(route, "RETREAT"));
    }

    private static Node crossingAndEnd(HunterRoute route) {
        return new Sequence("crossing-and-end", new Deferred("skip-crossing", () -> skipCrossing(route)), HunterCrossingFailures.end(route));
    }

    private static Node recoverBeforeRegearFailure(HunterRoute route) {
        return new Sequence("recover-before-regear-failure", HunterRegearAirTree.recoverDrop(route),
            new HunterNoteRegearFailure(route, "note-regear-failure", "REGEAR"));
    }

    private static Node returnToSavedAnchor(HunterRoute route) {
        return new Sequence("return-to-the-saved-anchor",
            new HunterNoteAcquisitionFailure(route),
            new Condition("memory-loaded", sensors -> route.session().memoryLoaded()),
            new Condition("acquisition-verdict-returned", sensors -> route.acquisition().verdictReturned()),
            new Condition("saved-anchor-pending", sensors -> route.session().area() == null && route.acquisition().returnAnchorPending()), new HunterArmAnchorReturn(route));
    }

    private static Node searchWithoutSavedTrail(HunterRoute route) {
        return new Sequence("no-trail-in-loaded-memory",
            new HunterNoteAcquisitionFailure(route),
            new Condition("memory-loaded", sensors -> route.session().memoryLoaded()),
            new Condition("acquisition-verdict-returned", sensors -> route.acquisition().verdictReturned()),
            new Condition("nothing-to-acquire", sensors -> route.acquisition().nothingToAcquire()),
            new Condition("island-known", sensors -> route.session().area() == null && route.search().islandKnown(route.session().dimension())),
            new HunterBeginGroupSearch(route, HunterSearchRequest.Reason.NO_TRAIL_AT_START));
    }

    private static Node skipCrossing(HunterRoute route) {
        HunterCheckContext context = route.crossingRun().skip();
        return context.returning() ? HunterReturnCrossingTree.build(context) : HunterSkipCrossingTree.build(context);
    }
}
