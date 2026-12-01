package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterResumeFrameSupport;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterEndCrossing;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterMarkCheckFailed;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterMarkPersistFailed;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterNoteCrossingShift;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAimAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirDropTree;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterTravelTree;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.hunter.route.relocation.HunterRelocationTree;
import com.hunterbuddy.behavior.hunter.route.relocation.HunterUserOrder;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Delay;
import com.hunterbuddy.behavior.nodes.timing.Timeout;

public final class HunterCrossingFailures {
    private static final int FINALIZATION_TICKS = 4800;
    private static final int RELOCATION_WAIT_TICKS = 100;

    private HunterCrossingFailures() {}

    public static Node recover(HunterCheckContext check) {
        return HunterAirDropTree.recover(check.route(), check.drop(), check::recoveryAnchor, check.reused()::stand);
    }

    public static Node fail(HunterCheckContext check, String stage, HunterCheckRecord.Result result) {
        return new Selector("relocate-or-fail(" + stage + ")", relocateForUserOrder(check, stage, !check.returning()),
            HunterTreeKit.recoverThen("recover-before-check-failure", recover(check), new HunterMarkCheckFailed(check, stage, result)));
    }

    public static Node persistFailed(HunterCheckContext check) {
        return HunterTreeKit.recoverThen("recover-before-persistence-failure", recover(check), new HunterMarkPersistFailed(check));
    }

    public static Node end(HunterRoute route) {
        return new Deferred("recover-before-crossing-finalization", () -> new Timeout(FINALIZATION_TICKS, route.crossingRun().skip() == null ? new Succeed()
            : new Sequence("recover-and-end-crossing", recover(route.crossingRun().skip()), HunterTreeKit.steadyFlight(route, new HunterEndCrossing(route)))));
    }

    public static Node frameFailure(HunterCheckContext check, HunterCheckRecord.Result failure) {
        return HunterTreeKit.recoverThen("recover-before-frame-failure", recover(check), new Selector("resume-or-abort-after-frame-started",
            new Sequence("resume-the-existing-frame", new Condition("existing-frame-support-can-be-reached", sensors -> HunterResumeFrameSupport.available(check)),
                HunterResumeFrameSupport.build(check)),
            new Sequence("shift-before-frame-started", new Condition("no-frame-block-placed", sensors -> check.noFrameBlockPlaced()),
                shiftOrAbort(check, "BUILD", failure)),
            relocateForUserOrder(check, "BUILD", !check.returning()),
            new HunterMarkCheckFailed(check, "BUILD", check.returnFailure())));
    }

    public static Node igniteFailure(HunterCheckContext check, HunterCheckRecord.Result failure) {
        return new Selector("shift-or-fail-ignite",
            new Sequence("shift-before-lighting-blocked-interior", new Condition("frame-interior-blocked", sensors -> check.interiorBlocked()),
                shiftOrAbort(check, "IGNITE", failure)),
            fail(check, "IGNITE", failure));
    }

    public static Node shiftOrAbort(HunterCheckContext check, String stage, HunterCheckRecord.Result failure) {
        return new Selector("shift-or-abort(" + stage + ")",
            new Sequence("shift-in-air", new Condition("crossing-attempts-left", sensors -> check.crossingAttemptsLeft()),
                recoverFlightForRetry(check), new HunterNoteCrossingShift(check)),
            relocateForUserOrder(check, stage, !check.returning()),
            HunterTreeKit.recoverThen("recover-before-crossing-abort", recover(check), new HunterMarkCheckFailed(check, stage, failure)));
    }

    private static Node relocateForUserOrder(HunterCheckContext check, String stage, boolean allowed) {
        return new Sequence("relocate-while-a-user-order-waits", new Condition("user-order-pending", sensors -> allowed && HunterUserOrder.pending(check.route())),
            new Selector("relocate-or-wait", new Sequence("relocate-then-retry", HunterRelocationTree.build(check.route(), "crossing-" + stage), new HunterNoteCrossingShift(check)),
                new Sequence("wait-before-relocating-again", new InventoryMilestone("note-relocation-wait", ctx -> {
                    check.route().runtime().log("ORDER_RELOCATE_FAILED stage=" + stage + " order=waiting");
                    check.route().pilot().waitOrderForRelocation("relocation failed at " + stage + ": waiting");
                }), new Delay(RELOCATION_WAIT_TICKS), new HunterNoteCrossingShift(check))));
    }

    private static Node recoverFlightForRetry(HunterCheckContext check) {
        HunterAirApproach approach = new HunterAirApproach(check.route(), check.aim()::target);
        return new Selector("recover-cut-before-retrying",
            new Condition("no-crossing-cut-to-recover", sensors -> check.drop().cut() == null
                || HunterDimension.from(sensors.dimensionKey()) != check.originDimension()),
            new Timeout(HunterTreeKit.stageTicks(check.route()), new Sequence("restore-flight-before-crossing-shift",
                recover(check), HunterAirDropTree.restoreElytraFlight(check.route(), check.drop()),
                new ReactiveSelector("wait-for-glide-before-shift",
                    new Guard(new Condition("crossing-glide-restored", Sensors::gliding), new Succeed()),
                    HunterTreeKit.guard("crossing-relaunch-needed", () -> true,
                        new Sequence("relaunch-crossing-flight", new HunterAimAirApproach(approach),
                            HunterTravelTree.airborne(check.route(), approach)))),
                new Condition("gliding-before-crossing-shift", Sensors::gliding))));
    }
}
