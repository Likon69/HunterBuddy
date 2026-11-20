package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterRefusePilot extends Action {
    private final HunterRoute route;
    private final String reason;

    public HunterRefusePilot(HunterRoute route, String reason) {
        super("refuse-pilot");
        this.route = route;
        this.reason = reason;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.runState().noteResult(reason);
            route.runtime().log("PILOT_REFUSED reason=" + route.runState().result());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
