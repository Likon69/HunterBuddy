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
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Delay;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;

import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.checkFallback;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.guard;


public final class HunterReusedPortalTree {
    public static final int REACH_TICKS = 600;
    private static final int PASS_PAUSE_TICKS = 20;
    private static final Key<String> APPROACH_FAILURE = new Key<>("hunter-reused-portal-approach-failure", String.class, Scope.OWNER, false);

    private HunterReusedPortalTree() {}

    static Key<String> approachFailureKey() { return APPROACH_FAILURE; }

    public static Key<String> landingFailureKey() { return APPROACH_FAILURE; }

    public static Node build(HunterCheckContext check) {
        HunterPortalApproach approach = new HunterPortalApproach();
        return guard("reused-opening-read", () -> check.reused().shape() != null,
            checkFallback("STAND", new Sequence("reach-existing-opening", new Timeout(REACH_TICKS, new HunterBeginStage(check, "STAND")), approach(check, approach),
                new Timeout(REACH_TICKS, new HunterNoteStandReached(check))), new HunterAbandonReusedPortal(check, approach)));
    }

    private static Node approach(HunterCheckContext check, HunterPortalApproach approach) {
        return new RepeatUntil("approach-until-at-opening", () -> atOpening(check), HunterPortalApproach.cyclePasses(), new Sequence("approach-pass",
            new Condition("approach-not-hopeless", sensors -> !approach.hopeless()),
            new Timeout(REACH_TICKS, new HunterBeginApproachPass(check, approach)),
            new Deferred("approach-step", () -> new Selector("step-or-note-failure",
                new Sequence("step-then-note-success", new RecordFailure(APPROACH_FAILURE, step(check, approach)),
                    new Deferred("note-approach-success", () -> { approach.succeeded(); return new Succeed(); })),
                new Timeout(REACH_TICKS, new HunterNoteApproachResult(approach)))),
            new Delay(PASS_PAUSE_TICKS)));
    }

    private static boolean atOpening(HunterCheckContext check) {
        BlockPos stand = check.reused().stand();
        var player = check.route().world().client().player;
        return check.insideReusedPortal() || stand != null && player != null && player.onGround() && !player.isFallFlying()
            && check.route().world().feet().equals(stand);
    }

    private static Node step(HunterCheckContext check, HunterPortalApproach approach) {
        return switch (approach.step()) {
            case LAND -> new Timeout(2 * REACH_TICKS, flyUntilLanding(check));
            case SET_DOWN -> HunterSetDownTree.build(check);
            case WALK -> new Timeout(REACH_TICKS, HunterReusedOpeningTrace.around(check, walk(check, approach)));
            case WALK_BREAK -> new Timeout(REACH_TICKS, HunterReusedOpeningTrace.around(check, walk(check, approach)));
        };
    }

    private static Node flyUntilLanding(HunterCheckContext check) {
        return HunterReusedOpeningTrace.around(check, new Sequence("fly-and-confirm-selected-portal-landing",
            HunterTravelTree.portalLanding(check, check.reused()::stand), new Timeout(REACH_TICKS, new HunterAwaitPortalLanding(check))));
    }

    private static Node walk(HunterCheckContext check, HunterPortalApproach approach) {
        return new ReactiveSelector("walk-to-opening-or-touch-portal",
            guard("inside-reused-portal", check::insideReusedPortal, new Succeed()),
            guard("walk-breaking-and-placing", () -> HunterApproachEdit.places(check, approach), new Deferred("reused-opening-walk-with-obsidian",
                () -> GroundTravel.breakingAndPlacing(check.reused().stand(), List.of(Items.OBSIDIAN), check.route().baritone(), check.route().outputs()))),
            guard("walk-breaking", () -> true, new Deferred("reused-opening-walk",
                () -> GroundTravel.build(check.reused().stand(), 0, check.route().baritone(), check.route().outputs()))));
    }
}
