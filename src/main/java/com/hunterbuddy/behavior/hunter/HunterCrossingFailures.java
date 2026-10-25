package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Succeed;
import com.hunterbuddy.behavior.nodes.Timeout;

final class HunterCrossingFailures {
    private static final int FINALIZATION_TICKS = 4800;

    private HunterCrossingFailures() {}

    static Node recover(HunterCheckContext check) {
        return HunterAirDropTree.recover(check.route, check.drop, check::recoveryAnchor, check.reused::stand);
    }

    static Node fail(HunterCheckContext check, String stage, HunterCheckRecord.Result result) {
        return HunterTreeKit.recoverThen("recover-before-check-failure", recover(check), new HunterMarkCheckFailed(check, stage, result));
    }

    static Node persistFailed(HunterCheckContext check) {
        return HunterTreeKit.recoverThen("recover-before-persistence-failure", recover(check), new HunterMarkPersistFailed(check));
    }

    static Node end(HunterRoute route) {
        return new Deferred("recover-before-crossing-finalization", () -> new Timeout(FINALIZATION_TICKS, route.skip == null ? new Succeed()
            : new Sequence("recover-and-end-crossing", recover(route.skip), HunterTreeKit.steadyFlight(route, new HunterEndCrossing(route)))));
    }

    static Node frameFailure(HunterCheckContext check, HunterCheckRecord.Result failure) {
        return HunterTreeKit.recoverThen("recover-before-frame-failure", recover(check), new Selector("abort-after-frame-started",
            new Sequence("shift-before-frame-started", new Condition("no-frame-block-placed", sensors -> check.noFrameBlockPlaced()),
                shiftOrAbort(check, "BUILD", failure)),
            new HunterMarkCheckFailed(check, "BUILD", check.returnFailure())));
    }

    static Node igniteFailure(HunterCheckContext check, HunterCheckRecord.Result failure) {
        return new Selector("shift-or-fail-ignite",
            new Sequence("shift-before-lighting-blocked-interior", new Condition("frame-interior-blocked", sensors -> check.interiorBlocked()),
                shiftOrAbort(check, "IGNITE", failure)),
            fail(check, "IGNITE", failure));
    }

    static Node shiftOrAbort(HunterCheckContext check, String stage, HunterCheckRecord.Result failure) {
        return HunterTreeKit.recoverThen("recover-before-crossing-retry", recover(check), new Selector("shift-or-abort(" + stage + ")",
            new Sequence("shift-in-air", new Condition("crossing-attempts-left", sensors -> check.crossingAttemptsLeft()), new HunterNoteCrossingShift(check)),
            new HunterMarkCheckFailed(check, stage, failure)));
    }
}
