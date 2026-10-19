package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Fail;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.Parallel;
import com.hunterbuddy.behavior.nodes.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.RepeatUntil;
import com.hunterbuddy.behavior.nodes.RestartPolicy;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.WaitUntil;
import com.hunterbuddy.behavior.trees.GroundTravel;
import java.util.function.BooleanSupplier;

public final class HunterPortalPassageTree {
    private HunterPortalPassageTree() {}

    public static Node build(HunterCheckContext check, HunterDimension target) {
        int step = check.route.settings.integer("portal-stage-seconds") * 20;
        String stage = target == HunterDimension.OVERWORLD ? "ENTER" : "RETURN";
        HunterCheckRecord.Result failure = target == HunterDimension.OVERWORLD ? HunterCheckRecord.Result.ABORTED : HunterCheckRecord.Result.FAILED_RETURN;
        return new RepeatUntil("passage-confirmed", () -> check.passageConfirmed(target), 16, new ReactiveSelector("portal-passage",
            guard("passage-arrived", check::passageArrived, HunterPortalCheckTree.fallback(stage, new HunterConfirmArrival(check, target),
                new HunterMarkCheckFailed(check, stage, failure))),
            guard("passage-expired", check::passageExpired, HunterPortalCheckTree.fallback(stage, new Fail(FailureCode.TIMEOUT, "armed portal passage expired"),
                new HunterMarkCheckFailed(check, stage, failure))),
            guard("cooldown-outside-portal", () -> check.cooldownOutsidePortal(target), HunterPortalCheckTree.fallback(stage,
                new WaitUntil(new Condition("portal-cooldown-over", sensors -> check.portalCooldownOver()), step), new HunterMarkCheckFailed(check, stage, failure))),
            guard("cooldown-inside-portal", check::cooldownInsidePortal, HunterPortalCheckTree.fallback(stage,
                new Sequence("exit-portal-for-cooldown", new HunterFindPortalExit(check, target),
                    new Deferred("portal-exit", () -> GroundTravel.withoutBreaking(check.exit, check.route.baritone, check.route.outputs))),
                new HunterMarkCheckFailed(check, stage, failure))),
            guard("ready-to-enter", () -> true, HunterPortalCheckTree.fallback(stage, new Parallel("enter-portal", ParallelPolicy.MAIN, RestartPolicy.ONCE,
                new Sequence("walk-and-wait-for-dimension", new Deferred("portal-base", () -> GroundTravel.withoutBreaking(check.portal(target).base(), check.route.baritone, check.route.outputs)),
                    new HunterWaitDimensionChange(check)),
                HunterPortalCheckTree.fallback(stage, new HunterArmPassage(check, target), new HunterMarkCheckFailed(check, stage, failure))),
                new HunterMarkCheckFailed(check, stage, failure)))));
    }

    private static Node guard(String name, BooleanSupplier fact, Node child) { return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child); }
}
