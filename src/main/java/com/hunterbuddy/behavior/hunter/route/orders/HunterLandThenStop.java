package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterAirborneDanger;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterRecoveryLanding;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;

public final class HunterLandThenStop {
    private static final int CONTACT_WAIT_TICKS = 100;

    private HunterLandThenStop() {}

    public static Node build(HunterRoute route, Node stop) {
        return build(route, stop, "land-then-stop", landedDry(route));
    }

    public static Node landedDry(HunterRoute route) {
        return new Sequence("await-contact-then-landed-dry", new WaitUntil(new Condition("ground-contact", sensors -> sensors.onGround() || sensors.inWater() || sensors.inLava() || sensors.gliding()),
            CONTACT_WAIT_TICKS), new HunterRequireLandedDry(route));
    }

    public static Node buildForImpossibleReturn(HunterRoute route, Node dryStop, Node afloatStop) {
        Node settled = new Selector("dry-or-afloat", new Sequence("dry-landing", landedDry(route), dryStop),
            new Sequence("afloat-landing", new Condition("in-water-out-of-lava", HunterAfloat::inWaterOutOfLava), HunterAfloat.holdSurface(route), afloatStop));
        return build(route, settled, "land-then-stop-impossible-return", null);
    }

    private static Node build(HunterRoute route, Node stop, String name, Node landed) {
        HunterLandingSite site = new HunterLandingSite(route, () -> true, () -> route.world().client().player.blockPosition(), () -> {},
            () -> route.runState().areaEnded() && route.world().client().player.isFallFlying()
                ? route.player().viewDistance() * 16 : HunterLandingFloorSearch.RADIUS);
        Node[] steps = landed == null
            ? new Node[] {regainGlideIfFalling(route), new Condition("landing-floor-search", sensors -> site.ready(sensors) || sensors.gliding()),
                new HunterAwaitLandingFloor(site), HunterLandingTree.flyDownIfGliding(route, site), landFreelyIfStillGliding(route), stop}
            : new Node[] {regainGlideIfFalling(route), new Condition("landing-floor-search", sensors -> site.ready(sensors) || sensors.gliding()),
                new HunterAwaitLandingFloor(site), HunterLandingTree.flyDownIfGliding(route, site), landFreelyIfStillGliding(route), landed, stop};
        return new Sequence(name, steps);
    }

    private static Node regainGlideIfFalling(HunterRoute route) {
        return new Selector("regain-glide-if-falling", new Sequence("falling-without-glide",
            new Condition("falling-far-above-the-ground", sensors -> HunterAirborneDanger.fallingWithoutGlide(sensors, HunterAirborneDanger.groundDistance(route.world(), sensors))),
            HunterRecoveryLanding.restoreGlideOrCatch(route)), new Succeed());
    }

    private static Node landFreelyIfStillGliding(HunterRoute route) {
        return new Selector("land-freely-if-still-gliding", new Sequence("free-landing", new Condition("still-gliding", sensors -> sensors.gliding() && route.session().area() == null),
            HunterRecoveryLanding.build(route)), new Succeed());
    }
}
