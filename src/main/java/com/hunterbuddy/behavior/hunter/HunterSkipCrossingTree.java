package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.RepeatUntil;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Timeout;
import java.util.function.BooleanSupplier;

public final class HunterSkipCrossingTree {
    private HunterSkipCrossingTree() {}

    public static Node build(HunterCheckContext check) {
        int step = check.route.settings.integer("portal-stage-seconds") * 20;
        return new Timeout(10 * step, new RepeatUntil("crossing-finished", check::finished, 64, new ReactiveSelector("skip-crossing",
            guard("crossing-failed", check::failed, HunterPortalCheckTree.fallback("ABORT",
                new Sequence("abort-crossing", HunterAirCrossing.recover(check), new HunterBeginStage(check, "ABORT"), new HunterAbortCheck(check),
                    new Timeout(step, new HunterMarkSkip(check, HunterNode.Skip.FAILED)), new HunterBeginStage(check, "PERSIST"),
                    new Timeout(step, new HunterPersistCheck(check))), HunterAirCrossing.persistFailed(check))),
            guard("crossed", check::inDestination, HunterPortalCheckTree.fallback("CROSSED",
                new Sequence("crossed", new HunterBeginStage(check, "CROSSED"), new Timeout(step, new HunterClassifyArrival(check)),
                    new Timeout(step, new HunterMarkSkip(check, HunterNode.Skip.EXPLORED)), new HunterPushCrossing(check), new HunterSwitchRouteDimension(check),
                    new HunterBeginStage(check, "PERSIST"), new Timeout(step, new HunterPersistCheck(check))), HunterAirCrossing.persistFailed(check))),
            guard("source-portal-lit", check::sourcePortalLit, HunterPortalCheckTree.fallback("ENTER",
                new Sequence("enter-crossing", new HunterBeginStage(check, "ENTER"), new Timeout(step, HunterPortalCheckTree.enter(check))),
                HunterAirCrossing.fail(check, "ENTER", HunterCheckRecord.Result.ABORTED))),
            guard("frame-complete", check::frameComplete, HunterPortalCheckTree.fallback("IGNITE",
                new Sequence("ignite-crossing", new HunterBeginStage(check, "IGNITE"), new Timeout(step, HunterPortalCheckTree.ignite(check))),
                HunterAirCrossing.fail(check, "IGNITE", HunterCheckRecord.Result.FAILED_PLACEMENT))),
            guard("frame-site-reached", check::frameSiteReached, HunterPortalCheckTree.fallback("BUILD",
                new Sequence("build-crossing", new HunterBeginStage(check, "BUILD"),
                    new Deferred("place-frame-in-air", () -> new Timeout(step, HunterPortalCheckTree.frame(check)))),
                HunterAirCrossing.frameFailure(check, HunterCheckRecord.Result.ABORTED))),
            guard("air-crossing-needed", () -> true, HunterPortalCheckTree.fallback("APPROACH",
                HunterAirCrossing.build(check, step, HunterCheckRecord.Result.ABORTED),
                HunterAirCrossing.fail(check, "APPROACH", HunterCheckRecord.Result.ABORTED))))));
    }

    private static Node guard(String name, BooleanSupplier fact, Node child) {
        return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child);
    }
}
