package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.FlightScope;
import com.hunterbuddy.behavior.trees.FlyToTree;

final class HunterRecoveryLanding {
    private HunterRecoveryLanding() {}

    static Node build(HunterRoute route) {
        FlightPlan plan = HunterTreeKit.flightPlan(route, route.player::feet);
        plan.equipmentJournal = route.journal;
        plan.oneWay = true;
        return FlightScope.unmeasured(plan, FlyToTree.land(plan));
    }
}
