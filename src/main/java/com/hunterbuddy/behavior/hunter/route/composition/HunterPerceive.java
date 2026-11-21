package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterPerceive extends Action {
    private final HunterRoute route;
    private static final Key<HunterRoute> ROUTE = new Key<>("hunter-route", HunterRoute.class, Scope.OWNER, false);

    public HunterPerceive(HunterRoute route) {
        super("perceive");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.pilot().noteMovement(ctx.sensors());
            route.runtime().tick(ctx.tick());
            route.runState().noteClockTick(ctx.tick());
            route.lineRun().observeLineTrails();
            route.lineRun().markLineCoverage();
            route.regear().tick(ctx.tick(), ctx.sensors());
            route.regear().refreshSupplies(ctx);
            route.flightDistance().observe(route.runtime().world().dimension(), ctx.sensors().x(), ctx.sensors().z());
            route.pilot().applyMapOrders(ctx.sensors());
            ctx.bb().set(ctx.owner(), ROUTE, route);
            return new Running(route.runtime().status());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
