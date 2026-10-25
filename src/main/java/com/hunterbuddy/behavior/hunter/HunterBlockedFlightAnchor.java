package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.TickContext;

final class HunterBlockedFlightAnchor extends Decorator {
    private final HunterRoute route;
    private HunterBlockedMove attempted;

    HunterBlockedFlightAnchor(HunterRoute route, Node child) {
        super("anchor-blocked-flight", child);
        this.route = route;
    }

    @Override
    protected void onStart(TickContext ctx) { attempted = route.beginBlockedFlightAnchor(); }

    @Override
    protected NodeResult onTick(TickContext ctx) { return child().execute(ctx); }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) { route.finishBlockedFlightAnchor(attempted, reason); }
}
