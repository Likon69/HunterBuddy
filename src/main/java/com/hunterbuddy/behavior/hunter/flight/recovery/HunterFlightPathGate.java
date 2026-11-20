package com.hunterbuddy.behavior.hunter.flight.recovery;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterFlightPathGate extends Decorator {
    private final HunterRoute route;
    private final HunterBlockedFlightControl control;

    public HunterFlightPathGate(HunterRoute route, Node child, HunterBlockedFlightControl control) {
        super("flight-without-unhandled-blockage", child);
        this.route = route;
        this.control = control;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (route.movement().flightPlan() != null) route.movement().flightPlan().pilot().observe(ctx);
        control.release(ctx);
        if (route.flightRecovery().blockedFlightControlRequired(ctx.sensors(), route.movement().flightTarget())) {
            child().halt(ctx, ExitReason.PREEMPTED);
            return new Running("air anchor or controlled flight until the next route destination");
        }
        return child().execute(ctx);
    }
}
