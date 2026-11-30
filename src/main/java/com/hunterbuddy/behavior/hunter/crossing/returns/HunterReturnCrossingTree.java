package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterSkipCrossingTree;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterAirCrossing;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterKeepSupport;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterAbortCheck;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterBeginStage;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterPersistCheck;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterPortalCheckTree;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingFailures;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAimAirApproach;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterTimedBranch;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterTravelTree;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import java.util.function.BooleanSupplier;
import net.minecraft.util.math.BlockPos;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.checkFallback;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.guard;

public final class HunterReturnCrossingTree {
    private static final HunterCheckRecord.Result FAILURE = HunterCheckRecord.Result.FAILED_RETURN;

    private HunterReturnCrossingTree() {}

    public static Node build(HunterCheckContext check) {
        int step = HunterTreeKit.stageTicks(check.route());
        Timeout crossing = new Timeout(HunterAirCrossing.CROSSING_STAGES * step, new RepeatUntil("return-crossing-finished", check::finished, HunterAirCrossing.STAGE_REPEATS,
            new ReactiveSelector("return-crossing",
                groundAppeared(check, step),
                abortFailedReturn(check, step),
                footingUnderfoot(check, step),
                persistReturned(check, step),
                flyBackToSource(check, step),
                completeReturn(check, step),
                enterReturnPortal(check, step),
                igniteReturnPortal(check, step),
                buildReturnPortal(check, step),
                findReturnPortal(check, step),
                approachByAir(check, step))));
        check.aim().trackCrossingTicks(crossing::remainingTicks);
        return HunterKeepSupport.during(check, crossing);
    }

    private static Node timedGuard(String stage, String name, BooleanSupplier fact, Node child) { return guard(name, fact, new HunterTimedBranch(stage, child)); }

    private static Node groundAppeared(HunterCheckContext check, int step) {
        return timedGuard("return:groundAppeared", "return-ground-in-view", () -> HunterRetryInPlace.due(check), new Timeout(step, new HunterRetryInPlace(check)));
    }

    private static Node abortFailedReturn(HunterCheckContext check, int step) {
        return timedGuard("return:abortFailedReturn", "return-failed", check::failed, checkFallback("ABORT",
            new Sequence("abort-return", HunterCrossingFailures.recover(check), new HunterBeginStage(check, "ABORT"), new HunterAbortCheck(check),
                persist(check, step)),
            HunterCrossingFailures.persistFailed(check)));
    }

    private static Node footingUnderfoot(HunterCheckContext check, int step) {
        HunterArrivalFooting footing = new HunterArrivalFooting(check);
        return timedGuard("return:footingUnderfoot", "hunter-arrival-needs-footing", footing::needed, checkFallback("FOOTING",
            new Sequence("place-footing-for-return", new HunterBeginStage(check, "FOOTING"), new Timeout(step, footing.build())),
            new Sequence("note-footing-failed-then-defer-or-fail", footing.noteFailure(), new Selector("defer-for-obsidian-or-record-failure",
                new HunterDeferArrivalFooting(check), HunterCrossingFailures.fail(check, "FOOTING", FAILURE)))));
    }

    private static Node persistReturned(HunterCheckContext check, int step) {
        return timedGuard("return:persistReturned", "return-ready-to-persist", check::readyToPersist, checkFallback("PERSIST",
            persistReturn(check, step),
            HunterCrossingFailures.persistFailed(check)));
    }

    private static Node persist(HunterCheckContext check, int step) {
        return new Sequence("persist-check", new HunterBeginStage(check, "PERSIST"), new Timeout(step, HunterTreeKit.steadyFlight(check.route(), new HunterPersistCheck(check))));
    }

    private static Node flyBackToSource(HunterCheckContext check, int step) {
        HunterAirApproach approach = new HunterAirApproach(check.route(), () -> sourceAtFlightHeight(check));
        return timedGuard("return:flyBackToSource", "return-arrival-offset", check::returnOffset, new Timeout(HunterAirCrossing.CROSSING_STAGES * step,
            new Sequence("fly-back-to-return-source", new HunterNoteReturnOffset(check), noteLookReturnBlocked(check),
                new HunterAimAirApproach(approach), HunterTravelTree.airborne(check.route(), approach))));
    }

    private static Node noteLookReturnBlocked(HunterCheckContext check) {
        return new InventoryMilestone("note-look-return-blocked", ctx -> {
            if (check.route().crossingRun().crossingHold().lookOnly()) check.route().runtime().log("LOOK_RETURN_BLOCKED crossing=" + check.returnCrossing().id()
                + " reason=the return portal is not under the bot and a look does not fly");
        });
    }

    private static BlockPos sourceAtFlightHeight(HunterCheckContext check) {
        BlockPos source = check.returnCrossing().source().block();
        return new BlockPos(source.getX(), check.route().player().feet().getY(), source.getZ());
    }

    private static Node completeReturn(HunterCheckContext check, int step) {
        return timedGuard("return:completeReturn", "return-crossed", check::inDestination, checkFallback("CROSSED",
            completeReturnSteps(check, step),
            HunterCrossingFailures.fail(check, "CROSSED", FAILURE)));
    }

    private static Node enterReturnPortal(HunterCheckContext check, int step) {
        return timedGuard("return:enterReturnPortal", "return-portal-lit", check::sourcePortalLit, checkFallback("ENTER",
            enterReturnPortalSteps(check, step),
            HunterCrossingFailures.fail(check, "ENTER", FAILURE)));
    }

    private static Node igniteReturnPortal(HunterCheckContext check, int step) {
        return timedGuard("return:igniteReturnPortal", "return-frame-complete", check::frameComplete, checkFallback("IGNITE",
            igniteReturnPortalSteps(check, step),
            HunterCrossingFailures.igniteFailure(check, FAILURE)));
    }

    private static Node buildReturnPortal(HunterCheckContext check, int step) {
        return timedGuard("return:buildReturnPortal", "return-frame-site-reached", check::frameSiteReached, checkFallback("BUILD",
            new Sequence("build-return-portal", new HunterBeginStage(check, "BUILD"),
                returnFrameInAir(step, check)),
            HunterCrossingFailures.frameFailure(check, FAILURE)));
    }

    private static Node findReturnPortal(HunterCheckContext check, int step) {
        return timedGuard("return:findReturnPortal", "return-portal-not-searched", check::returnPortalUnsearched, checkFallback("FIND",
            findReturnPortalSteps(check, step),
            HunterCrossingFailures.fail(check, "FIND", FAILURE)));
    }

    private static Node approachByAir(HunterCheckContext check, int step) {
        return timedGuard("return:approachByAir", "air-return-needed", () -> !check.route().acquisition().noTraceReturnPending(), checkFallback("APPROACH",
            HunterAirCrossing.build(check, step, FAILURE),
            HunterCrossingFailures.fail(check, "APPROACH", FAILURE)));
    }

    private static Deferred returnFrameInAir(int step, HunterCheckContext check) {
        return new Deferred("return-frame-in-air", () -> new Timeout(step, HunterPortalCheckTree.frame(check)));
    }

    private static Sequence persistReturn(HunterCheckContext check, int step) {
        return new Sequence("persist-return", new HunterBeginStage(check, "PERSIST"), new Timeout(step, HunterTreeKit.steadyFlight(check.route(), new HunterPersistCheck(check))));
    }

    private static Sequence completeReturnSteps(HunterCheckContext check, int step) {
        return new Sequence("complete-return", new HunterBeginStage(check, "CROSSED"), HunterSkipCrossingTree.restoreElytra(check),
                new Timeout(step, HunterTreeKit.steadyFlight(check.route(), new HunterCompleteReturn(check))));
    }

    private static Sequence enterReturnPortalSteps(HunterCheckContext check, int step) {
        return new Sequence("enter-return-portal", new HunterBeginStage(check, "ENTER"), new Timeout(step, HunterPortalCheckTree.enter(check)));
    }

    private static Sequence igniteReturnPortalSteps(HunterCheckContext check, int step) {
        return new Sequence("ignite-return-portal", new HunterBeginStage(check, "IGNITE"), new Timeout(step, HunterPortalCheckTree.ignite(check)));
    }

    private static Sequence findReturnPortalSteps(HunterCheckContext check, int step) {
        return new Sequence("find-return-portal", new HunterBeginStage(check, "FIND"), new Timeout(step, new HunterFindReturnPortal(check)));
    }
}
