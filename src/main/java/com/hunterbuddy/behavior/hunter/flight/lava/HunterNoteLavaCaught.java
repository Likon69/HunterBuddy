package com.hunterbuddy.behavior.hunter.flight.lava;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterCatchMethod;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteLavaCaught extends Action {
    private final HunterRoute route;
    private final HunterCatchMethod method;

    public HunterNoteLavaCaught(HunterRoute route, HunterCatchMethod method) {
        super("note-lava-fall-caught(" + method + ")");
        this.route = route;
        this.method = method;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.lava().noteCaught(method, ctx.sensors());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
