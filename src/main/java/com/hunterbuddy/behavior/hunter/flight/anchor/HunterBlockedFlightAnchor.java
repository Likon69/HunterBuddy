package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterBlockedMove;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterBlockedFlightAnchor extends Decorator {
    private final HunterRoute route;
    private HunterBlockedMove attempted;

    public HunterBlockedFlightAnchor(HunterRoute route, Node child) {
        super("anchor-blocked-flight", child);
        this.route = route;
    }

    @Override
    protected void onStart(TickContext ctx) { attempted = route.flightRecovery().beginBlockedFlightAnchor(); }

    @Override
    protected NodeResult onTick(TickContext ctx) { return child().execute(ctx); }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) { route.flightRecovery().finishBlockedFlightAnchor(attempted, reason, route.movement().flightTarget()); }
}
