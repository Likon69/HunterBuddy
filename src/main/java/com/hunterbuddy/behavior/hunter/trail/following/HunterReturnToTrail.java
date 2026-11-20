package com.hunterbuddy.behavior.hunter.trail.following;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMoveKind;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.util.math.BlockPos;

public final class HunterReturnToTrail extends Action {
    private final HunterRoute route;

    public HunterReturnToTrail(HunterRoute route) {
        super("return-to-known-trail");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos destination = route.branch().returnToTrail();
            if (destination == null) return Success.INSTANCE;
            if (route.movement().reached(destination, HunterMoveKind.RETURN)) {
                route.branch().clearReturnToTrail();
                return Success.INSTANCE;
            }
            route.movement().aim(destination, ctx);
            return new Running("returning to the next known cell on the engaged trail");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
