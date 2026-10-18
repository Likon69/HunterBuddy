package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Composite;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.trees.FlyToTree;

public final class HunterFlight extends Composite {
    public HunterFlight(HunterRoute route, FlightPlan plan, HunterRouteBrain brain) {
        super("hunter-observed-continuous-flight", brain, FlyToTree.build(plan));
        plan.cruiseThrough = true;
        plan.observer = ctx -> route.observe(ctx, plan, brain);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) { return children().get(1).execute(ctx); }
}
