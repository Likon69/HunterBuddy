package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.core.TickContext;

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
            route.pilot().observeLineTrails();
            route.lineRun().markLineCoverage();
            route.regear().tick(ctx.tick(), ctx.sensors());
            route.regear().refreshSupplies(ctx);
            route.flightDistance().observe(route.runtime().world().dimension(), ctx.sensors().x(), ctx.sensors().z());
            ctx.bb().set(ctx.owner(), ROUTE, route);
            return new Running(route.runtime().status());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
