package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.ConfirmFlightArrival;
import com.hunterbuddy.behavior.nodes.Landing;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.SteadyFlight;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.Touchdown;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;

public final class HunterNativeLanding extends Decorator {
    public HunterNativeLanding(FlightPlan plan, HunterSettings settings) {
        super("hunter-land-after-native-flight", new Landing(new Timeout(settings.integer("portal-stage-seconds") * 20,
            new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
                new Sequence("hunter-select-dry-floor-and-touch-down",
                    new SteadyFlight(plan, new HunterNativeLandingSite(plan)), new Timeout(400, new Touchdown(plan)),
                    new Timeout(100, new ConfirmFlightArrival(plan)))))));
    }

    @Override
    protected NodeResult onTick(TickContext ctx) { return child().execute(ctx); }
}
