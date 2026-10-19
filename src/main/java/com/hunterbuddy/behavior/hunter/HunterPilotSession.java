package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterPilotSession extends Decorator {
    private static final Key<HunterRoute> ROUTE = new Key<>("hunter-route", HunterRoute.class, Scope.OWNER, false);
    private final HunterRoute route;

    public HunterPilotSession(HunterRoute route, Node child) { super("hunter-perception-during-pilot-mission", child); this.route = route; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        route.runtime.tick(ctx.tick());
        route.flightDistance.observe(route.runtime.world().dimension(), ctx.sensors().x(), ctx.sensors().z());
        ctx.bb().set(ctx.owner(), ROUTE, route);
        if (route.runtime.world().dimension() == HunterDimension.NETHER && ctx.sensors().y() < 128 && !route.baritone.elytraAvailable()) {
            route.result = "Nether under-roof autopilot requires the native Baritone elytra process";
            route.runtime.log("PILOT_REFUSED reason=" + route.result);
            child().halt(ctx, ExitReason.ABORTED);
            ctx.stopBot(ExitReason.STOPPED, route.result);
            return Success.INSTANCE;
        }
        return child().execute(ctx);
    }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) {
        route.runtime.log("PILOT_TREE_STOP reason=" + reason + " detail=" + route.result);
    }
}
