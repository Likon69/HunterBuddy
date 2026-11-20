package com.hunterbuddy.behavior.hunter.flight.recovery;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;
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
        if (route.movement().flightPlan() != null) route.movement().flightPlan().observer.accept(ctx);
        control.release(ctx);
        if (route.flightRecovery().blockedFlightControlRequired(ctx.sensors())) {
            child().halt(ctx, ExitReason.PREEMPTED);
            return new Running("air anchor or controlled flight until the next route destination");
        }
        return child().execute(ctx);
    }
}
