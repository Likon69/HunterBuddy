package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterNoteStandReached;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterBeginStage;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterAwaitPortalLanding;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterTravelTree;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.checkFallback;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.guard;


public final class HunterReusedPortalTree {
    public static final int REACH_TICKS = 600;

    private HunterReusedPortalTree() {}

    public static Node build(HunterCheckContext check) {
        return guard("reused-opening-read", () -> check.reused().shape() != null,
            checkFallback("STAND", new Sequence("reach-existing-opening",
                land(check), new HunterBeginStage(check, "STAND"), timedWalk(check), new HunterNoteStandReached(check)),
                new HunterAbandonReusedPortal(check)));
    }

    private static Node timedWalk(HunterCheckContext check) {
        return new Deferred("remaining-portal-reach-budget", () -> new Timeout(
            (int) Math.max(1, REACH_TICKS - check.reused().approachTicks(check.route().runState().clockTick())), walk(check)));
    }

    private static Node land(HunterCheckContext check) {
        return new Selector("on-ground-or-native-landing",
            new Condition("already-inside-reused-opening", sensors -> check.insideReusedPortal()),
            new Condition("already-standing", sensors -> sensors.onGround() && !sensors.gliding()
                && sensors.feetY() == check.reused().stand().getY()),
            flyUntilLanding(check));
    }

    private static Node flyUntilLanding(HunterCheckContext check) {
        return new Sequence("fly-and-confirm-selected-portal-landing",
            HunterTravelTree.portalLanding(check, check.reused()::stand), new HunterAwaitPortalLanding(check));
    }

    private static Node walk(HunterCheckContext check) {
        return new ReactiveSelector("walk-to-opening-or-touch-portal",
            guard("inside-reused-portal", check::insideReusedPortal, new Succeed()),
            guard("walk-to-stand", () -> true, new Deferred("reused-opening-walk", () ->
                GroundTravel.withoutBreaking(check.reused().stand(), check.route().baritone(), check.route().outputs()))));
    }
}
