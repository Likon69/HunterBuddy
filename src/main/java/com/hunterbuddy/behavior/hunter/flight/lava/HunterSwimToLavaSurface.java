package com.hunterbuddy.behavior.hunter.flight.lava;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.resource.MovementIntent;

public final class HunterSwimToLavaSurface extends Action {
    private final HunterRoute route;

    public HunterSwimToLavaSurface(HunterRoute route) {
        super("swim-to-lava-surface");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!ctx.sensors().inLava() || !HunterLavaTerrain.headInLava(route.world())) return Success.INSTANCE;
            route.outputs().movement(ctx.owner(), new MovementIntent(false, false, false, false, true, false, false));
            return new Running("holding jump to swim up to the lava surface");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
