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
    private boolean started;

    public HunterApproachCrossing(HunterRoute route) {
        super("approach-crossing-point");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        route.startApproach();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos point = route.crossingApproachPoint();
            if (point == null) return Success.INSTANCE;
            long key = HunterCell.key(point.getX() >> 4, point.getZ() >> 4);
            if (route.approachReached(point, key)) return Success.INSTANCE;
            Long waypoint = route.travelWaypoint(key, "CROSSING_PATH x=" + point.getX() + " z=" + point.getZ(), !started);
            if (waypoint != null) route.aim(waypoint, ctx);
            started = true;
            return new Running("approaching the crossing point over known terrain");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) {
        if (reason != ExitReason.ABORTED && reason != ExitReason.FAILED) route.finishApproach();
    }
}
