package com.hunterbuddy.behavior.hunter.flight.recovery;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.FlightScope;
import com.hunterbuddy.behavior.trees.FlyToTree;

public final class HunterRecoveryLanding {
    private HunterRecoveryLanding() {}

    public static Node build(HunterRoute route) {
        FlightPlan plan = HunterTreeKit.flightPlan(route, route.player()::feet);
        plan.equipmentJournal = route.journal();
        return FlightScope.unmeasured(plan, FlyToTree.land(plan));
    }
}
