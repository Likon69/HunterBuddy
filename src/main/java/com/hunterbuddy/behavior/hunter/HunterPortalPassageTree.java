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
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.WaitUntil;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.GroundTravel;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterPortalPassageTree {
    private HunterPortalPassageTree() {}

    public static Node build(HunterCheckContext check, HunterDimension target) {
        int step = check.route.settings.integer("portal-stage-seconds") * 20;
        String stage = target == check.targetDimension ? "ENTER" : "RETURN";
        HunterCheckRecord.Result failure = target == check.targetDimension ? HunterCheckRecord.Result.ABORTED : HunterCheckRecord.Result.FAILED_RETURN;
        return new RepeatUntil("passage-confirmed", () -> check.passageConfirmed(target), 16, new ReactiveSelector("portal-passage",
            guard("passage-arrived", check::passageArrived, HunterPortalCheckTree.fallback(stage, new HunterConfirmArrival(check, target),
                HunterAirCrossing.fail(check, stage, failure))),
            guard("passage-expired", check::passageExpired, HunterPortalCheckTree.fallback(stage, new Fail(FailureCode.TIMEOUT, "armed portal passage expired"),
                HunterAirCrossing.fail(check, stage, failure))),
            guard("cooldown-outside-portal", () -> check.cooldownOutsidePortal(target), HunterPortalCheckTree.fallback(stage,
                new WaitUntil(new Condition("portal-cooldown-over", sensors -> check.portalCooldownOver()), step), HunterAirCrossing.fail(check, stage, failure))),
            guard("cooldown-inside-portal", check::cooldownInsidePortal, HunterPortalCheckTree.fallback(stage,
                new Sequence("exit-portal-for-cooldown", new HunterFindPortalExit(check, target),
                    walk(check, target, "portal-exit", () -> check.exit)),
                HunterAirCrossing.fail(check, stage, failure))),
            guard("ready-to-enter", () -> true, HunterPortalCheckTree.fallback(stage, new Parallel("enter-portal", ParallelPolicy.ALL, RestartPolicy.ONCE,
                new Sequence("walk-and-wait-for-dimension", enterWalk(check, target),
                    new HunterWaitDimensionChange(check)),
                new HunterArmPassage(check, target)),
                HunterAirCrossing.fail(check, stage, failure)))));
    }

    private static Node enterWalk(HunterCheckContext check, HunterDimension target) {
        return new Deferred("choose-portal-entry-walk", () -> new Timeout(check.route.settings.integer("portal-stage-seconds") * 20,
            check.platform != null && target == check.targetDimension
                ? new Sequence("manual-aerial-entry", walk(check, target, "approach-opening",
                    () -> check.stand != null ? check.stand : check.site.stand().offset(check.site.front().getOpposite())),
                    walk(check, target, "step-inside-opening",
                        () -> check.stand != null ? check.stand.offset(check.normal.getOpposite()) : check.site.origin().up()))
                : GroundTravel.withoutBreaking(check.portal(target).base(), check.route.baritone, check.route.outputs)));
    }

    private static Node walk(HunterCheckContext check, HunterDimension target, String name, Supplier<BlockPos> point) {
        return new Deferred(name, () -> new Timeout(200, check.platform != null && target == check.targetDimension
            ? new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, new HunterStepOnto(check, point))
            : GroundTravel.withoutBreaking(point.get(), check.route.baritone, check.route.outputs)));
    }

    private static Node guard(String name, BooleanSupplier fact, Node child) { return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child); }
}
