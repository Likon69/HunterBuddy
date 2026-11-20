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

public final class HunterSwimAside extends Action {
    private final HunterRoute route;
    private final int ticks;
    private int swum;

    public HunterSwimAside(HunterRoute route, int ticks) {
        super("swim-up-and-forward-before-retry");
        this.route = route;
        this.ticks = ticks;
    }

    @Override
    protected void onActionStart(TickContext ctx) { swum = 0; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!ctx.sensors().inLava() || ++swum > ticks) return Success.INSTANCE;
            route.outputs().movement(ctx.owner(), new MovementIntent(true, false, false, false, true, false, false));
            return new Running("swimming up and forward before the next lava escape round");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
