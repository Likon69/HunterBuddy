package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Sequence;

public final class HunterLandThenStop {
    private HunterLandThenStop() {}

    public static Node build(HunterRoute route, Node stop) {
        HunterLandingSite site = new HunterLandingSite(route, () -> true);
        return new Sequence("land-then-stop", new Condition("landing-floor-search", sensors -> site.ready(sensors) || sensors.gliding()),
            new HunterAwaitLandingFloor(site), HunterLandingTree.flyDownIfGliding(route, site), new HunterRequireLandedDry(route), stop);
    }
}
