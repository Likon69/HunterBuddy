package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.nodes.flight.FlightScope;
import com.hunterbuddy.behavior.nodes.flight.Landing;
import com.hunterbuddy.behavior.nodes.flight.SteadyFlight;
import com.hunterbuddy.behavior.nodes.flight.Touchdown;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;

final class HunterSetDownTree {
    private static final int SET_DOWN_TICKS = 1200;

    private HunterSetDownTree() {}

    static Node build(HunterCheckContext check) {
        return new Deferred("set-down-where-the-bot-is", () -> {
            HunterRoute route = check.route();
            FlightPlan plan = HunterTreeKit.flightPlan(route, route.player()::feet);
            plan.pilot().useEquipmentJournal(route.journal());
            return FlightScope.unmeasured(plan, new Landing(new Timeout(SET_DOWN_TICKS, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK),
                LeasePolicy.WAIT, new Sequence("find-dry-floor-and-touch-down",
                    new SteadyFlight(plan, new HunterChooseSetDownFloor(plan)), new Touchdown(plan))))));
        });
    }
}
