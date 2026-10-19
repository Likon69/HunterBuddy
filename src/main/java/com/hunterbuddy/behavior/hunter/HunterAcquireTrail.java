package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterAcquireTrail extends Action {
    private final HunterRoute route;

    public HunterAcquireTrail(HunterRoute route) {
        super("acquire-trail");
        this.route = route;
        limit(route.settings.integer("acquire-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) { route.nothingToAcquire = false; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        route.nothingToAcquire = false;
        try {
            HunterGrid grid = route.runtime.regions().grid();
            if (grid == null || !route.memoryLoaded()) return waiting(ctx, "waiting for regional memory and perception");
            double heading = Math.toRadians(route.world.client().player.getYaw() + 90);
            HunterSegment segment = route.navigation.nearest(grid, route.dimension(), route.x(), route.z(), heading, route.tuning());
            if (segment != null) {
                route.select(segment, heading);
                route.aim(route.lastKnown, ctx);
                route.acquired = true;
                route.waiting(null, ctx.tick());
                return Success.INSTANCE;
            }
            if (!route.frontierReady()) return waiting(ctx, "waiting for saved private frontier");
            if (route.next == null) {
                route.nothingToAcquire = true;
                route.retryFrontierRead();
                route.waiting("no private trail in sight (highway excluded)", ctx.tick());
                return new Running("waiting for an observed private trail segment");
            }
            route.frontier = route.next;
            route.frontierExhausted = false;
            route.aim(route.frontier.target(), ctx);
            route.acquired = true;
            route.waiting(null, ctx.tick());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private NodeResult waiting(TickContext ctx, String reason) {
        route.waiting(reason, ctx.tick());
        return new Running(reason);
    }
}
