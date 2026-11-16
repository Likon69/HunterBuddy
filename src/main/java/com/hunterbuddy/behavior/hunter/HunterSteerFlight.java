package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.FlightPlan;

public final class HunterSteerFlight extends Action {
    private final HunterRoute route;
    private final FlightPlan plan;

    public HunterSteerFlight(HunterRoute route, FlightPlan plan) {
        super("steer-flight");
        this.route = route;
        this.plan = plan;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (route.target != null && !route.target.equals(plan.destination)) {
                plan.destination = route.target;
                plan.landing = null;
                plan.bestDistance = Math.hypot(plan.destination.getX() + 0.5 - route.player.x(), plan.destination.getZ() + 0.5 - route.player.z());
                plan.improvedAt = ctx.tick();
            }
            return new Running("steering toward the route target");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
