package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterTickClock;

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
            HunterTickClock.stage("tree-before-perceive");
            route.pilot().noteMovement(ctx.sensors());
            HunterTickClock.stage("note-movement");
            route.runtime().tick(ctx.tick());
            route.runState().noteClockTick(ctx.tick());
            route.lineRun().observeLineTrails();
            HunterTickClock.stage("line-trails");
            route.lineRun().markLineCoverage();
            HunterTickClock.stage("line-coverage");
            route.regear().tick(ctx.tick(), ctx.sensors());
            HunterTickClock.stage("regear-tick");
            route.regear().refreshSupplies(ctx);
            HunterTickClock.stage("regear-supplies");
            route.flightDistance().observe(route.runtime().world().dimension(), ctx.sensors().x(), ctx.sensors().z());
            route.pilot().applyMapOrders(ctx.sensors());
            HunterTickClock.stage("map-orders");
            ctx.bb().set(ctx.owner(), ROUTE, route);
            return new Running(route.runtime().status());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
