package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterAirCrossing;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterAbortCheck;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterBeginStage;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterMarkSkip;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterPersistCheck;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterPortalCheckTree;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterNoteCrossingCost;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterSeenPortalBudget;
import com.hunterbuddy.behavior.hunter.crossing.returns.HunterPushCrossing;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.checkFallback;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.guard;


public final class HunterSkipCrossingTree {
    private HunterSkipCrossingTree() {}

    public static Node build(HunterCheckContext check) {
        int step = HunterTreeKit.stageTicks(check.route());
        Timeout crossing = new Timeout(HunterSeenPortalBudget.ticks(check, HunterAirCrossing.CROSSING_STAGES * step), new RepeatUntil("crossing-finished", check::finished, HunterAirCrossing.STAGE_REPEATS,
            new ReactiveSelector("skip-crossing",
                abortFailedCrossing(check, step),
                finishCrossed(check, step),
                enterLitPortal(check, step),
                igniteCompleteFrame(check, step),
                buildFrame(check, step),
                approachByAir(check, step))));
        check.aim().trackCrossingTicks(crossing::remainingTicks);
        return crossing;
    }

    private static Node abortFailedCrossing(HunterCheckContext check, int step) {
        return guard("crossing-failed", check::failed, checkFallback("ABORT",
            new Sequence("abort-crossing", HunterCrossingFailures.recover(check), new HunterBeginStage(check, "ABORT"), new HunterAbortCheck(check),
                new Timeout(step, HunterTreeKit.steadyFlight(check.route(), new HunterMarkSkip(check, HunterNode.Skip.FAILED))), persist(check, step)),
            HunterCrossingFailures.persistFailed(check)));
    }

    private static Node finishCrossed(HunterCheckContext check, int step) {
        return guard("crossed", check::inDestination, checkFallback("CROSSED", crossedSteps(check, step),
            HunterCrossingFailures.persistFailed(check)));
    }

    private static Node crossedSteps(HunterCheckContext check, int step) {
        return new Sequence("crossed", new HunterBeginStage(check, "CROSSED"), new Timeout(step, HunterTreeKit.steadyFlight(check.route(), new HunterClassifyArrival(check))),
            new Timeout(step, HunterTreeKit.steadyFlight(check.route(), new HunterMarkSkip(check, HunterNode.Skip.EXPLORED))), new HunterPushCrossing(check),
            new HunterNoteCrossingLaunched(check), new HunterNoteCrossingCost(check),
            new HunterSwitchRouteDimension(check), persist(check, step));
    }

    private static Node persist(HunterCheckContext check, int step) {
        return new Sequence("persist-check", new HunterBeginStage(check, "PERSIST"), new Timeout(step, HunterTreeKit.steadyFlight(check.route(), new HunterPersistCheck(check))));
    }

    private static Node enterLitPortal(HunterCheckContext check, int step) {
        return guard("source-portal-lit", check::sourcePortalLit, checkFallback("ENTER",
            new Sequence("enter-crossing", new HunterBeginStage(check, "ENTER"), new Timeout(step, HunterPortalCheckTree.enter(check))),
            HunterCrossingFailures.fail(check, "ENTER", HunterCheckRecord.Result.ABORTED)));
    }

    private static Node igniteCompleteFrame(HunterCheckContext check, int step) {
        return guard("frame-complete", check::frameComplete, checkFallback("IGNITE",
            new Sequence("ignite-crossing", new HunterBeginStage(check, "IGNITE"), new Timeout(step, HunterPortalCheckTree.ignite(check))),
            HunterCrossingFailures.igniteFailure(check, HunterCheckRecord.Result.FAILED_PLACEMENT)));
    }

    private static Node buildFrame(HunterCheckContext check, int step) {
        return guard("frame-site-reached", check::frameSiteReached, checkFallback("BUILD",
            new Sequence("build-crossing", new HunterBeginStage(check, "BUILD"),
                new Deferred("place-frame-in-air", () -> new Timeout(step, HunterPortalCheckTree.frame(check)))),
            HunterCrossingFailures.frameFailure(check, HunterCheckRecord.Result.ABORTED)));
    }

    private static Node approachByAir(HunterCheckContext check, int step) {
        return guard("air-crossing-needed", () -> true, checkFallback("APPROACH",
            HunterAirCrossing.build(check, step, HunterCheckRecord.Result.ABORTED),
            HunterCrossingFailures.fail(check, "APPROACH", HunterCheckRecord.Result.ABORTED)));
    }
}
