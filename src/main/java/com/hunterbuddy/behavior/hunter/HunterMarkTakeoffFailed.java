package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterMarkTakeoffFailed extends Action {
    private final HunterRoute route;

    public HunterMarkTakeoffFailed(HunterRoute route) {
        super("mark-takeoff-failed");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            String reason = java.util.Objects.requireNonNullElse(route.flightFailure, route.failure(ctx));
            BlockPos feet = route.world.feet();
            route.runtime.log("TAKEOFF_FAILED reason=" + reason);
            route.end = new HunterRouteEnd(HunterRouteEnd.Kind.STUCK,
                "cannot take off at " + feet.getX() + "," + feet.getY() + "," + feet.getZ() + ": " + reason);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
