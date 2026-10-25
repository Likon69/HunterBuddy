package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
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
        route.startApproach();
        route.paths.forget();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos point = route.crossingApproachPoint();
            if (point == null) return Success.INSTANCE;
            long key = HunterCell.key(point.getX() >> 4, point.getZ() >> 4);
            if (route.approachReached(point, key)) {
                route.finishFlightPoint();
                return Success.INSTANCE;
            }
            HunterPathResult<Long> waypoint = route.travelWaypoint(key, "CROSSING_PATH x=" + point.getX() + " z=" + point.getZ());
            if (waypoint instanceof HunterPathResult.Pending<Long>) return new Running("waiting for the known-terrain crossing path");
            route.aim(waypoint.require(), ctx);
            return new Running("approaching the crossing point over known terrain");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) {
        if (reason != ExitReason.ABORTED && reason != ExitReason.FAILED) route.finishApproach();
    }
}
