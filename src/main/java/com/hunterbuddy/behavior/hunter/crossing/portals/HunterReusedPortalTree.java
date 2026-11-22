package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterNoteStandReached;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterBeginStage;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterAwaitPortalLanding;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterTravelTree;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterReusedOpeningTrace;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.checkFallback;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.guard;


public final class HunterReusedPortalTree {
    public static final int REACH_TICKS = 600;
    private static final Key<String> LANDING_FAILURE = new Key<>("hunter-reused-portal-landing-failure", String.class, Scope.OWNER, false);

    private HunterReusedPortalTree() {}

    public static Key<String> landingFailureKey() { return LANDING_FAILURE; }

    public static Node build(HunterCheckContext check) {
        return guard("reused-opening-read", () -> check.reused().shape() != null,
            checkFallback("STAND", new Timeout(2 * REACH_TICKS, new Sequence("reach-existing-opening",
                land(check), new HunterBeginStage(check, "STAND"), timedWalk(check), new HunterNoteStandReached(check))),
                new Timeout(REACH_TICKS, new HunterAbandonReusedPortal(check))));
    }

    private static Node timedWalk(HunterCheckContext check) {
        return new Deferred("remaining-portal-reach-budget", () -> new Timeout(
            (int) Math.max(1, REACH_TICKS - check.reused().approachTicks(check.route().runState().clockTick())),
            HunterReusedOpeningTrace.around(check, walk(check))));
    }

    private static Node land(HunterCheckContext check) {
        return new ReactiveSelector("on-ground-or-native-landing",
            guard("already-inside-reused-opening", check::insideReusedPortal, new Succeed()),
            new Guard(new Condition("already-standing", sensors -> sensors.onGround() && !sensors.gliding()
                && sensors.feetY() == check.reused().stand().getY()), new Succeed()),
            guard("otherwise", () -> true, new RecordFailure(LANDING_FAILURE, flyUntilLanding(check))));
    }

    private static Node flyUntilLanding(HunterCheckContext check) {
        return HunterReusedOpeningTrace.around(check, new Sequence("fly-and-confirm-selected-portal-landing",
            HunterTravelTree.portalLanding(check, check.reused()::stand), new Timeout(REACH_TICKS, new HunterAwaitPortalLanding(check))));
    }

    private static Node walk(HunterCheckContext check) {
        return new ReactiveSelector("walk-to-opening-or-touch-portal",
            guard("inside-reused-portal", check::insideReusedPortal, new Succeed()),
            guard("walk-to-stand", () -> true, new Deferred("reused-opening-walk", () ->
                GroundTravel.withoutBreaking(check.reused().stand(), check.route().baritone(), check.route().outputs()))));
    }
}
