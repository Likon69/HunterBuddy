package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import net.minecraft.util.math.BlockPos;

public final class HunterApproachCrossing extends Action {
    private final HunterRoute route;

    public HunterApproachCrossing(HunterRoute route) {
        super("approach-crossing-point");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        route.crossingApproach().startApproach();
        route.navigation().paths().forget();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos point = route.crossingApproach().crossingApproachPoint();
            if (point == null) return Success.INSTANCE;
            long key = HunterCell.key(point.getX() >> 4, point.getZ() >> 4);
            if (route.crossingApproach().approachReached(point, key)) {
                route.movement().finishFlightPoint();
                return Success.INSTANCE;
            }
            var context = route.crossingRun().skip();
            if (context != null && context.skipNode() != null && route.pilot().crossingOrdered(context.skipNode())) {
                route.movement().aim(key, ctx);
                return new Running("flying directly to the ordered crossing point");
            }
            HunterPathResult<Long> waypoint = route.movement().travelWaypoint(key, "CROSSING_PATH x=" + point.getX() + " z=" + point.getZ());
            if (waypoint instanceof HunterPathResult.Pending<Long>) return new Running("waiting for the known-terrain crossing path");
            route.movement().aim(waypoint.require(), ctx);
            return new Running("approaching the crossing point over known terrain");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) {
        if (reason != ExitReason.ABORTED && reason != ExitReason.FAILED) route.crossingApproach().finishApproach();
    }
}
