package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterObserveRoute extends Action {
    private final HunterRoute route;
    private double previousX;
    private double previousZ;

    public HunterObserveRoute(HunterRoute route) {
        super("observe-route");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        previousX = ctx.sensors().x();
        previousZ = ctx.sensors().z();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.refresh(ctx.tick());
            route.noteTrailProgress(ctx);
            route.observeVisibleTrail(ctx);
            HunterGrid grid = route.runtime.regions().grid();
            if (grid != null && !route.recovering() && (route.following() || route.inGap() || route.searching())) {
                int radius = route.world.client().options.getClampedViewDistance();
                if (route.navigation.trailInView(grid, route.dimension(), route.x(), route.z(), radius, route.era())) route.noOldSince = -1;
                else if (route.noOldSince < 0) route.noOldSince = ctx.tick();
            }
            double distance = Math.hypot(ctx.sensors().x() - previousX, ctx.sensors().z() - previousZ);
            previousX = ctx.sensors().x();
            previousZ = ctx.sensors().z();
            if (route.following() && route.runtime.world().dimension() == HunterDimension.NETHER && distance < 64) {
                HunterGrid nether = route.runtime.regions().grid(HunterDimension.NETHER);
                if (nether != null) nether.checkStats.trailBlocks += distance;
            }
            return new Running("hunter route " + route.stage());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
