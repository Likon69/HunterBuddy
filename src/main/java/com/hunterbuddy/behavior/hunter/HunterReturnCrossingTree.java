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

public final class HunterReturnCrossingTree {
    private HunterReturnCrossingTree() {}

    public static Node build(HunterCheckContext check) {
        int step = check.route.settings.integer("portal-stage-seconds") * 20;
        return new Timeout(10 * step, new RepeatUntil("return-crossing-finished", check::finished, 64,
            new ReactiveSelector("return-crossing",
                guard("return-failed", check::failed, HunterPortalCheckTree.fallback("ABORT",
                    new Sequence("abort-return", HunterAirCrossing.recover(check), new HunterBeginStage(check, "ABORT"), new HunterAbortCheck(check),
                        new HunterBeginStage(check, "PERSIST"), new Timeout(step, new HunterPersistCheck(check))), HunterAirCrossing.persistFailed(check))),
                guard("return-ready-to-persist", check::readyToPersist, HunterPortalCheckTree.fallback("PERSIST",
                    new Sequence("persist-return", new HunterBeginStage(check, "PERSIST"), new Timeout(step, new HunterPersistCheck(check))),
                    HunterAirCrossing.persistFailed(check))),
                guard("return-crossed", check::inDestination, HunterPortalCheckTree.fallback("CROSSED",
                    new Sequence("complete-return", new HunterBeginStage(check, "CROSSED"), new Timeout(step, new HunterCompleteReturn(check))),
                    HunterAirCrossing.fail(check, "CROSSED", HunterCheckRecord.Result.FAILED_RETURN))),
                guard("return-portal-lit", check::sourcePortalLit, HunterPortalCheckTree.fallback("ENTER",
                    new Sequence("enter-return-portal", new HunterBeginStage(check, "ENTER"), new Timeout(step, HunterPortalCheckTree.enter(check))),
                    HunterAirCrossing.fail(check, "ENTER", HunterCheckRecord.Result.FAILED_RETURN))),
                guard("return-frame-complete", check::frameComplete, HunterPortalCheckTree.fallback("IGNITE",
                    new Sequence("ignite-return-portal", new HunterBeginStage(check, "IGNITE"), new Timeout(step, HunterPortalCheckTree.ignite(check))),
                    HunterAirCrossing.fail(check, "IGNITE", HunterCheckRecord.Result.FAILED_RETURN))),
                guard("return-frame-site-reached", check::frameSiteReached, HunterPortalCheckTree.fallback("BUILD",
                    new Sequence("build-return-portal", new HunterBeginStage(check, "BUILD"),
                        new Deferred("return-frame-in-air", () -> new Timeout(step, HunterPortalCheckTree.frame(check)))),
                    HunterAirCrossing.frameFailure(check, HunterCheckRecord.Result.FAILED_RETURN))),
                guard("return-portal-not-searched", () -> !check.returnPortalSearched, HunterPortalCheckTree.fallback("FIND",
                    new Sequence("find-return-portal", new HunterBeginStage(check, "FIND"), new Timeout(step, new HunterFindReturnPortal(check))),
                    HunterAirCrossing.fail(check, "FIND", HunterCheckRecord.Result.FAILED_RETURN))),
                guard("air-return-needed", () -> true, HunterPortalCheckTree.fallback("APPROACH",
                    HunterAirCrossing.build(check, step, HunterCheckRecord.Result.FAILED_RETURN),
                    HunterAirCrossing.fail(check, "APPROACH", HunterCheckRecord.Result.FAILED_RETURN))))));
    }

    private static Node guard(String name, BooleanSupplier fact, Node child) {
        return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child);
    }
}
