package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

final class HunterFlightPathGate extends Decorator {
    private final HunterRoute route;
    private final HunterBlockedFlightControl control;

    HunterFlightPathGate(HunterRoute route, Node child, HunterBlockedFlightControl control) {
        super("flight-without-unhandled-blockage", child);
        this.route = route;
        this.control = control;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (route.flightPlan != null) route.flightPlan.observer.accept(ctx);
        control.release(ctx);
        if (route.blockedFlightControlRequired(ctx.sensors())) {
            child().halt(ctx, ExitReason.PREEMPTED);
            return new Running("air anchor or controlled flight until the next route destination");
        }
        return child().execute(ctx);
    }
}
