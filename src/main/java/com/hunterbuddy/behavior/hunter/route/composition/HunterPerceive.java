package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterFreezeWatch;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterHealthDrop;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterTickClock;
import com.hunterbuddy.behavior.hunter.route.line.HunterLeadWatch;

public final class HunterPerceive extends Action {
    private final HunterRoute route;
    private final HunterHealthDrop health = new HunterHealthDrop();
    private final HunterFreezeWatch freezeWatch;
    private static final Key<HunterRoute> ROUTE = new Key<>("hunter-route", HunterRoute.class, Scope.OWNER, false);

    public HunterPerceive(HunterRoute route) {
        super("perceive");
        this.route = route;
        freezeWatch = new HunterFreezeWatch(route.runtime()::log);
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected void onActionStart(TickContext ctx) { freezeWatch.start(); }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) {
        freezeWatch.stop();
        HunterTickClock.expect(false);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterTickClock.expect(route.world().available());
            HunterTickClock.stage("tree-before-perceive");
            route.pilot().noteMovement(ctx.sensors());
            HunterTickClock.stage("note-movement");
            route.runtime().tick(ctx.tick());
            route.runState().noteClockTick(ctx.tick());
            health.observe(route.world().client().player, route.runtime()::log);
            route.lineRun().observeLineTrails();
            HunterLeadWatch.observe(route);
            HunterTickClock.stage("line-trails");
            route.lineRun().markLineCoverage();
            HunterTickClock.stage("line-coverage");
            route.regear().tick(ctx.tick(), ctx.sensors());
            HunterTickClock.stage("regear-tick");
            route.regear().refreshSupplies(ctx);
            HunterTickClock.stage("regear-supplies");
            route.flightDistance().observe(route.runtime().world().dimension(), ctx.sensors().x(), ctx.sensors().z());
            route.requests().obsidianHold().observe(route.player(), route.settings(), route.runtime().world().server(), route.session().dimension(), route.runtime()::log);
            route.pilot().applyMapOrders(ctx.sensors());
            HunterTickClock.stage("map-orders");
            ctx.bb().set(ctx.owner(), ROUTE, route);
            return new Running(route.runtime().status());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
