package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.Parallel;
import com.hunterbuddy.behavior.nodes.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.RecordFailure;
import com.hunterbuddy.behavior.nodes.RestartPolicy;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.SteadyFlight;
import com.hunterbuddy.behavior.nodes.StopBot;
import com.hunterbuddy.behavior.nodes.Succeed;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import java.util.function.BooleanSupplier;

public final class HunterPilotTree {
    private HunterPilotTree() {}

    public static Node build(HunterRoute route) {
        route.runtime.found().follow(() -> route.dimension() == route.runtime.world().dimension() ? route.segment : null, () -> route.stateRestored);
        route.runtime.found().ignore(new HunterOwnBlocks(route)::contains);
        FlightPlan hold = new FlightPlan(route.world::feet, route.world::feet, false, route.world, route.baritone, route.outputs);
        hold.equipmentJournal = route.journal;
        int acquire = route.settings.integer("acquire-seconds") * 20;
        Node decision = new ReactiveSelector("hunter-pilot-decision",
            new Guard(new Condition("missed-box-cleanup-first", sensors -> route.regear.boxMissed()),
                HunterRouteTree.fallback("BOX_MISSED", HunterBoxTree.forget(route), new HunterNoteRegearFailure(route, "note-box-cleanup-failure", "BOX_MISSED")))
                .stayWhile(new Condition("until-missed-box-forgotten", sensors -> true)),
            guard("palette-new-chunks-disabled", route::paletteChunksDisabled, HunterRouteTree.fallback("REFUSE_XAERO", new Sequence("refuse-xaero-and-stop",
                new Selector("finish-xaero-refusal-report",
                    HunterRouteTree.fallback("REFUSE_XAERO_REPORT", new HunterRefusePilot(route, "XaeroPlus Palette New Chunks must be enabled and saved to disk"),
                        new HunterNoteRouteFailure(route, "REFUSE_XAERO_REPORT")), new Succeed()),
                StopBot.withReason(ExitReason.STOPPED, ctx -> route.result)), new HunterNoteRouteFailure(route, "REFUSE_XAERO"))),
            guard("nether-roof-unsupported", route::netherRoofUnsupported, HunterRouteTree.fallback("REFUSE_PILOT", new Sequence("refuse-pilot-and-stop",
                new Selector("finish-refusal-report",
                    HunterRouteTree.fallback("REFUSE", new HunterRefusePilot(route, "Nether under-roof autopilot requires the native Baritone elytra process"), new HunterNoteRouteFailure(route, "REFUSE")), new Succeed()),
                StopBot.withReason(ExitReason.STOPPED, ctx -> route.result)), new HunterNoteRouteFailure(route, "REFUSE_PILOT"))),
            guard("gliding-without-chestplate", route::glidingWithoutChestplate, HunterRouteTree.fallback("REFUSE_NO_CHESTPLATE", new Sequence("refuse-no-chestplate-and-stop",
                new Selector("finish-no-chestplate-report",
                    HunterRouteTree.fallback("REFUSE_CHESTPLATE", new HunterRefusePilot(route, "no chestplate while gliding"), new HunterNoteRouteFailure(route, "REFUSE_CHESTPLATE")), new Succeed()),
                StopBot.withReason(ExitReason.STOPPED, ctx -> route.result)), new HunterNoteRouteFailure(route, "REFUSE_NO_CHESTPLATE"))),
            guard("pilot-state-pending", route::pilotStatePending, HunterRouteTree.fallback("RESTORE",
                new Timeout(Integer.MAX_VALUE, new Sequence("restore-pilot-and-release", new HunterRestorePilotState(route),
                    new Selector("restored-pilot-claim", new Condition("trail-not-restored", sensors -> route.trailNotRestored()),
                        new HunterReleasePilotClaim(route)))), new HunterNoteRouteFailure(route, "RESTORE"))),
            guard("end-reached", route::endReached, HunterRouteTree.fallback("END_ACTION", new Sequence("report-end-and-stop",
                new Selector("finish-regear-cleanup", new Sequence("cleanup-before-end",
                    new Condition("regear-cleanup-needed", sensors -> route.regear.cleanupNeeded()),
                    HunterRouteTree.fallback("REGEAR_CLEANUP", new Deferred("cleanup-regear", () ->
                        new Timeout(route.settings.integer("regear-seconds") * 20, HunterRegearCleanupTree.build(route))),
                        new HunterNoteCleanupFailure(route, "UNIT"))), new Succeed()),
                new Selector("finish-end-report",
                    HunterRouteTree.fallback("END", new HunterReportEnd(route), new HunterNoteRouteFailure(route, "END")), new Succeed()),
                new Selector("finish-found-retreat", new Sequence("found-retreat",
                    new Condition("found-end", sensors -> route.foundEnd()),
                    HunterRouteTree.fallback("RETREAT", new Deferred("retreat-out-of-sight", () -> HunterRetreatTree.build(route)),
                        new HunterNoteRouteFailure(route, "RETREAT"))), new Succeed()),
                new Selector("end-action", new Sequence("disconnect-at-end",
                    new Condition("end-action-disconnect", sensors -> route.endActionDisconnect()),
                    StopBot.disconnecting(ExitReason.COMPLETED, ctx -> route.end.reason())),
                    StopBot.withReason(ExitReason.COMPLETED, ctx -> route.end.reason()))), new HunterNoteRouteFailure(route, "END_ACTION"))),
            guard("check-selected", route::checkSelected, new Selector("finish-selected-check",
                new RecordFailure(HunterRoute.FAILURE, new Sequence("check-and-end",
                    new Deferred("portal-check", () -> HunterPortalCheckTree.build(route.check)), new HunterEndCheck(route))),
                new Sequence("note-check-failure-and-end", new HunterNoteRouteFailure(route, "CHECK"), new HunterEndCheck(route)))),
            guard("skip-selected", route::skipSelected, HunterRouteTree.fallback("CROSSING",
                new Sequence("crossing-and-end", new Deferred("skip-crossing", () -> HunterSkipCrossingTree.build(route.skip)), new HunterEndCrossing(route)),
                new HunterEndCrossing(route))),
            new Guard(new Condition("regear-needed", sensors -> route.regear.needed()), HunterRouteTree.fallback("REGEAR",
                new Deferred("regear", () -> HunterRegearTree.build(route)), new HunterNoteRegearFailure(route, "note-regear-failure", "REGEAR")))
                .stayWhile(new Condition("until-finished", sensors -> true)),
            guard("trail-acquired", route::trailAcquired, HunterRouteTree.fallback("FLIGHT", HunterTrailFlightTree.build(route), new HunterNoteRouteFailure(route, "FLIGHT"))),
            guard("no-trail-yet", route::noTrailYet, HunterRouteTree.fallback("ACQUIRE", new Sequence("acquire-and-release",
                new Timeout(acquire, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
                    new SteadyFlight(hold, new HunterAcquireTrail(route)))), new HunterReleasePilotClaim(route)),
                new Selector("acquisition-failure", new Sequence("no-trail-in-loaded-memory",
                    new HunterNoteAcquisitionFailure(route),
                    new Condition("memory-loaded", sensors -> route.memoryLoaded()),
                    new Condition("acquisition-expired", sensors -> route.acquisitionExpired()),
                    new Condition("nothing-to-acquire", sensors -> route.nothingToAcquire), new HunterMarkNoTrailAtStart(route)),
                    new HunterNoteRouteFailure(route, "ACQUIRE")))));
        return new Timeout(Integer.MAX_VALUE, new Parallel("hunter-pilot", ParallelPolicy.MAIN, RestartPolicy.restart(Integer.MAX_VALUE),
            decision, HunterRouteTree.fallback("PERCEIVE", new HunterPerceive(route), new HunterNoteRouteFailure(route, "PERCEIVE")),
            HunterRouteTree.fallback("FOUND", new HunterNoteFound(route), new HunterNoteRouteFailure(route, "FOUND")),
            HunterRouteTree.fallback("PERSIST", new HunterPersistPilotState(route), new HunterNoteRouteFailure(route, "PERSIST"))));
    }

    private static Node guard(String name, BooleanSupplier fact, Node child) {
        return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child);
    }
}
