package com.hunterbuddy.behavior.hunter;

import static com.hunterbuddy.behavior.hunter.HunterTreeKit.checkFallback;
import static com.hunterbuddy.behavior.hunter.HunterTreeKit.guard;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Succeed;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.WaitUntil;
import com.hunterbuddy.behavior.trees.GroundTravel;
import java.util.List;
import net.minecraft.item.Items;

final class HunterReusedPortalTree {
    static final int REACH_TICKS = 600;

    private HunterReusedPortalTree() {}

    static Node build(HunterCheckContext check) {
        return guard("reused-opening-read", () -> check.reused.shape() != null,
            checkFallback("STAND", new Sequence("reach-existing-opening",
                land(check), new HunterBeginStage(check, "STAND"), timedWalk(check), new HunterNoteStandReached(check)),
                new HunterAbandonReusedPortal(check)));
    }

    private static Node timedWalk(HunterCheckContext check) {
        return new Deferred("remaining-portal-reach-budget", () -> new Timeout(
            (int) Math.max(1, REACH_TICKS - check.reused.approachTicks(check.route.clockTick)), walk(check)));
    }

    private static Node land(HunterCheckContext check) {
        return new Selector("on-ground-or-native-landing",
            new Condition("already-standing", sensors -> sensors.onGround() && !sensors.gliding()),
            flyUntilLanding(check));
    }

    private static Node flyUntilLanding(HunterCheckContext check) {
        return new ReactiveSelector("native-flight-until-first-ground-tick",
            new Guard(new Condition("landed-after-flight", sensors -> sensors.onGround() && !sensors.gliding()),
                new HunterAwaitPortalLanding(check)),
            new Guard(new Condition("continue-native-flight", sensors -> !sensors.onGround() || sensors.gliding()), new Sequence("fly-and-await-ground",
                HunterTravelTree.portalLanding(check, check.reused::stand),
                new WaitUntil(new Condition("touching-ground", sensors -> sensors.onGround() && !sensors.gliding()), REACH_TICKS))));
    }

    private static Node walk(HunterCheckContext check) {
        return new ReactiveSelector("walk-to-opening-or-touch-portal",
            guard("inside-reused-portal", check::insideReusedPortal, new Succeed()),
            guard("walk-to-stand", () -> true, new Deferred("reused-opening-walk", () ->
                GroundTravel.placingWithoutBreaking(check.reused.stand(), List.of(Items.OBSIDIAN), check.route.baritone, check.route.outputs))));
    }
}
