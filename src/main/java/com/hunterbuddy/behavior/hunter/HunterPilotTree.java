package com.hunterbuddy.behavior.hunter;

import static com.hunterbuddy.behavior.hunter.HunterTreeKit.guard;

import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.Parallel;
import com.hunterbuddy.behavior.nodes.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.RestartPolicy;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.StopBot;
import com.hunterbuddy.behavior.nodes.Succeed;
import com.hunterbuddy.behavior.nodes.Timeout;
import java.util.function.BooleanSupplier;

public final class HunterPilotTree {
    private static final String XAERO_MESSAGE = "XaeroPlus Palette New Chunks must be enabled and saved to disk";
    private static final String ROOF_MESSAGE = "Nether under-roof autopilot requires the native Baritone elytra process";
    private static final String CHESTPLATE_MESSAGE = "no chestplate while gliding";

    private HunterPilotTree() {}

    private record Refusal(String label, String stopName, String reportName, String reportLabel, String message) {}

    public static Node build(HunterRoute route) {
        route.runtime.found().follow(() -> route.dimension() == route.runtime.world().dimension() ? route.segment : null, () -> route.stateRestored);
        route.runtime.found().ignore(new HunterOwnBlocks(route)::contains);
        return new Timeout(Integer.MAX_VALUE, new Parallel("hunter-pilot", ParallelPolicy.MAIN, RestartPolicy.restart(Integer.MAX_VALUE),
            decide(route),
            HunterTreeKit.fallback("PERCEIVE", new HunterPerceive(route), new HunterNoteRouteFailure(route, "PERCEIVE")),
            HunterTreeKit.fallback("FOUND", new HunterNoteFound(route), new HunterNoteRouteFailure(route, "FOUND")),
            HunterTreeKit.fallback("PERSIST", new HunterPersistPilotState(route), new HunterNoteRouteFailure(route, "PERSIST")),
            HunterTreeKit.fallback("LAVA_WATCH", new HunterWatchLava(route), new HunterNoteRouteFailure(route, "LAVA_WATCH"))));
    }

    private static Node decide(HunterRoute route) {
        return new ReactiveSelector("hunter-pilot-decision",
            glidingTowardLava(route),
            fallingTowardLava(route),
            escapeLava(route),
            forgetMissedBox(route),
            refuseWhen("palette-new-chunks-disabled", route::paletteChunksDisabled, route, new Refusal("REFUSE_XAERO",
                "refuse-xaero-and-stop", "finish-xaero-refusal-report", "REFUSE_XAERO_REPORT", XAERO_MESSAGE)),
            refuseWhen("nether-roof-unsupported", route::netherRoofUnsupported, route, new Refusal("REFUSE_PILOT",
                "refuse-pilot-and-stop", "finish-refusal-report", "REFUSE", ROOF_MESSAGE)),
            refuseWhen("gliding-without-chestplate", route::glidingWithoutChestplate, route, new Refusal("REFUSE_NO_CHESTPLATE",
                "refuse-no-chestplate-and-stop", "finish-no-chestplate-report", "REFUSE_CHESTPLATE", CHESTPLATE_MESSAGE)),
            restoreState(route),
            endRun(route),
            crossAndEnd(route),
            regear(route),
            searchForGroups(route),
            flyTrail(route),
            acquireTrail(route));
    }

    private static Node glidingTowardLava(HunterRoute route) {
        return new Guard(new Condition("gliding-toward-lava", route.lava::glidingTowardLava), HunterTreeKit.fallback("LAVA_GLIDE",
            HunterLavaGlideTree.build(route), new HunterNoteRouteFailure(route, "LAVA_GLIDE")))
            .stayWhile(new Condition("lava-glide-not-clear", sensors -> !route.lava.glideClearOfLava(sensors)));
    }

    private static Node fallingTowardLava(HunterRoute route) {
        return new Guard(new Condition("falling-toward-lava", route.lava::fallingTowardLava), HunterTreeKit.fallback("LAVA_FALL",
            HunterLavaFallTree.build(route), new HunterNoteRouteFailure(route, "LAVA_FALL")))
            .stayWhile(new Condition("until-lava-catch-finished", route.lava::outOfLava));
    }

    private static Node escapeLava(HunterRoute route) {
        return new Guard(new Condition("in-lava", route.lava::escapeWanted), HunterTreeKit.fallback("LAVA_ESCAPE",
            HunterLavaEscapeTree.build(route), new HunterNoteLavaEscapeFailed(route)));
    }

    private static Node forgetMissedBox(HunterRoute route) {
        return new Guard(new Condition("missed-box-cleanup-first", sensors -> route.regear.boxMissed()),
            HunterTreeKit.fallback("BOX_MISSED", HunterBoxTree.forget(route), new HunterNoteRegearFailure(route, "note-box-cleanup-failure", "BOX_MISSED")))
            .stayWhile(new Condition("until-missed-box-forgotten", sensors -> true));
    }

    private static Node refuseWhen(String name, BooleanSupplier fact, HunterRoute route, Refusal refusal) {
        return guard(name, fact, HunterTreeKit.fallback(refusal.label(), new Sequence(refusal.stopName(),
            new Selector(refusal.reportName(), HunterTreeKit.fallback(refusal.reportLabel(), new HunterRefusePilot(route, refusal.message()),
                new HunterNoteRouteFailure(route, refusal.reportLabel())), new Succeed()),
            StopBot.withReason(ExitReason.STOPPED, ctx -> route.result)), new HunterNoteRouteFailure(route, refusal.label())));
    }

    private static Node restoreState(HunterRoute route) {
        return guard("pilot-state-pending", route::pilotStatePending, HunterTreeKit.fallback("RESTORE",
            new Timeout(Integer.MAX_VALUE, new Sequence("restore-pilot-and-release", new HunterRestorePilotState(route),
                new Selector("restored-pilot-claim", new Condition("trail-not-restored", sensors -> route.trailNotRestored()),
                    new HunterReleasePilotClaim(route)))), new HunterNoteRouteFailure(route, "RESTORE")));
    }

    private static Node endRun(HunterRoute route) {
        return guard("end-reached", route::endReached, HunterTreeKit.fallback("END_ACTION", new Sequence("report-end-and-stop",
            cleanupBeforeEnd(route), reportEnd(route), retreatWhenFound(route), finishEndAction(route)),
            new HunterNoteRouteFailure(route, "END_ACTION")));
    }

    private static Node cleanupBeforeEnd(HunterRoute route) {
        return new Selector("finish-regear-cleanup", new Sequence("cleanup-before-end",
            new Condition("regear-cleanup-needed", sensors -> route.regear.cleanupNeeded()),
            HunterTreeKit.fallback("REGEAR_CLEANUP", new Deferred("cleanup-regear", () ->
                new Timeout(HunterTreeKit.regearTicks(route), HunterRegearCleanupTree.build(route))),
                new HunterNoteCleanupFailure(route, "UNIT"))), new Succeed());
    }

    private static Node reportEnd(HunterRoute route) {
        return new Selector("finish-end-report",
            HunterTreeKit.fallback("END", new HunterReportEnd(route), new HunterNoteRouteFailure(route, "END")), new Succeed());
    }

    private static Node retreatWhenFound(HunterRoute route) {
        return new Selector("finish-found-retreat", new Sequence("found-retreat",
            new Condition("found-end", sensors -> route.foundEnd()),
            HunterTreeKit.fallback("RETREAT", new Deferred("retreat-out-of-sight", () -> HunterRetreatTree.build(route)),
                new HunterNoteRouteFailure(route, "RETREAT"))), new Succeed());
    }

    private static Node finishEndAction(HunterRoute route) {
        return new Selector("end-action", new Sequence("disconnect-at-end",
            new Condition("end-action-disconnect", sensors -> route.endActionDisconnect()),
            StopBot.disconnecting(ExitReason.COMPLETED, ctx -> route.end.reason())),
            StopBot.withReason(ExitReason.COMPLETED, ctx -> route.end.reason()));
    }

    private static Node crossAndEnd(HunterRoute route) {
        return guard("skip-selected", route::skipSelected, HunterTreeKit.fallback("CROSSING",
            new Sequence("crossing-and-end", new Deferred("skip-crossing", () -> route.skip.returning()
                ? HunterReturnCrossingTree.build(route.skip) : HunterSkipCrossingTree.build(route.skip)), HunterCrossingFailures.end(route)),
            HunterCrossingFailures.end(route)));
    }

    private static Node regear(HunterRoute route) {
        return new Guard(new Condition("regear-needed", sensors -> route.regear.needed()), HunterTreeKit.fallback("REGEAR",
            new Deferred("regear", () -> HunterRegearTree.build(route)),
            new Sequence("recover-before-regear-failure", HunterRegearAirTree.recoverDrop(route),
                new HunterNoteRegearFailure(route, "note-regear-failure", "REGEAR"))))
            .stayWhile(new Condition("until-finished", sensors -> true));
    }

    private static Node searchForGroups(HunterRoute route) {
        return guard("group-search-active", route.search::active,
            HunterTreeKit.fallback("SEARCH", HunterSearchTree.build(route), new HunterNoteRouteFailure(route, "SEARCH")));
    }

    private static Node flyTrail(HunterRoute route) {
        return guard("trail-acquired", route::trailAcquired,
            HunterTreeKit.fallback("FLIGHT", HunterTrailFlightTree.build(route), new HunterNoteRouteFailure(route, "FLIGHT")));
    }

    private static Node acquireTrail(HunterRoute route) {
        return guard("no-trail-yet", route::noTrailYet, HunterTreeKit.fallback("ACQUIRE", acquireAndRelease(route), noTrailAtStart(route)));
    }

    private static Node acquireAndRelease(HunterRoute route) {
        int acquire = HunterTreeKit.ticks(route.settings.integer("acquire-seconds"));
        return new Sequence("acquire-and-release",
            new Timeout(acquire, HunterTreeKit.steadyFlight(route, new HunterAcquireTrail(route))), new HunterReleasePilotClaim(route));
    }

    private static Node noTrailAtStart(HunterRoute route) {
        return new Selector("acquisition-failure", new Sequence("no-trail-in-loaded-memory",
            new HunterNoteAcquisitionFailure(route),
            new Condition("memory-loaded", sensors -> route.memoryLoaded()),
            new Condition("acquisition-expired", sensors -> route.acquisitionExpired()),
            new Condition("nothing-to-acquire", sensors -> route.nothingToAcquire), new HunterBeginGroupSearch(route, HunterSearchRequest.Reason.NO_TRAIL_AT_START)),
            new HunterNoteRouteFailure(route, "ACQUIRE"));
    }
}
