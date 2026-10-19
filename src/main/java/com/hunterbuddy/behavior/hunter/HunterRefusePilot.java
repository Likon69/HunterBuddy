package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterRefusePilot extends Action {
    private final HunterRoute route;

    public HunterRefusePilot(HunterRoute route) {
        super("refuse-pilot");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.result = "Nether under-roof autopilot requires the native Baritone elytra process";
            route.runtime.log("PILOT_REFUSED reason=" + route.result);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
