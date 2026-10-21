package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterProbeAway extends Action {
    private final HunterRoute route;

    public HunterProbeAway(HunterRoute route) {
        super("probe-modern-trail-away");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!route.modernTrail.awayStarted()) route.runtime.log("PROBE_AWAY start");
            route.modernTrail.noteAwayProbe(ctx);
            double x = ctx.sensors().x();
            double z = ctx.sensors().z();
            double dx = route.highways.distance(route.dimension(), x + 16, z) - route.highways.distance(route.dimension(), x - 16, z);
            double dz = route.highways.distance(route.dimension(), x, z + 16) - route.highways.distance(route.dimension(), x, z - 16);
            if (dx != 0 || dz != 0) route.modernTrail.setWanted(Math.atan2(dz, dx));
            route.heading = route.modernTrail.turn();
            route.aimProbe(ctx);
            return new Running("probing away from the highway for a modern trail continuation");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
