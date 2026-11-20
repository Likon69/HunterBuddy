package com.hunterbuddy.behavior.hunter.flight.following;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;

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
            if (route.movement().target() != null && !route.movement().target().equals(plan.destination)) {
                plan.destination = route.movement().target();
                plan.landing = null;
                plan.bestDistance = Math.hypot(plan.destination.getX() + 0.5 - route.player().x(), plan.destination.getZ() + 0.5 - route.player().z());
                plan.improvedAt = ctx.tick();
            }
            return new Running("steering toward the route target");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
