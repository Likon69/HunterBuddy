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

public final class HunterLandThenStop {
    private HunterLandThenStop() {}

    public static Node build(HunterRoute route, Node stop) {
        HunterLandingSite site = new HunterLandingSite(route, () -> true);
        return new Sequence("land-then-stop", regainGlideIfFalling(route), new Condition("landing-floor-search", sensors -> site.ready(sensors) || sensors.gliding()),
            new HunterAwaitLandingFloor(site), HunterLandingTree.flyDownIfGliding(route, site), landFreelyIfStillGliding(route), new HunterRequireLandedDry(route), stop);
    }

    private static Node regainGlideIfFalling(HunterRoute route) {
        return new Selector("regain-glide-if-falling", new Sequence("falling-without-glide",
            new Condition("falling-far-above-the-ground", sensors -> HunterAirborneDanger.fallingWithoutGlide(sensors, HunterAirborneDanger.groundDistance(route.world(), sensors))),
            HunterRecoveryLanding.restoreGlideOrCatch(route)), new Succeed());
    }

    private static Node landFreelyIfStillGliding(HunterRoute route) {
        return new Selector("land-freely-if-still-gliding", new Sequence("free-landing", new Condition("still-gliding", Sensors::gliding),
            HunterRecoveryLanding.build(route)), new Succeed());
    }
}
