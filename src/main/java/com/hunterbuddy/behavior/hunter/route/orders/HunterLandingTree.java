package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.nodes.flight.BaritoneElytraTo;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;

public final class HunterLandingTree {
    private HunterLandingTree() {}

    public static Node flyDownIfGliding(HunterRoute route, HunterLandingSite site) {
        return new Selector("fly-down-if-gliding", new Sequence("baritone-lands-itself", new Condition("gliding", Sensors::gliding),
            HunterTreeKit.fallback("LAND_FLIGHT", new Sequence("choose-floor-and-fly",
                new HunterChooseLandDestination(route, site),
                new WithLease(Set.of(Resource.BARITONE, Resource.ROCKETS), LeasePolicy.WAIT,
                    new BaritoneElytraTo(HunterChooseLandDestination.destinationKey(), route.baritone(), route.outputs()).limit(Integer.MAX_VALUE))),
                new HunterNoteLandFlightFailure(route))),
            new Succeed());
    }
}
