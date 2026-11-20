package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.TickContext;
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
    protected void onStop(TickContext ctx, ExitReason reason) { route.flightRecovery().finishBlockedFlightAnchor(attempted, reason); }
}
