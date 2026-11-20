package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterDropRefusedLeg extends Action {
    private final HunterRoute route;

    public HunterDropRefusedLeg(HunterRoute route) {
        super("drop-refused-leg");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (route.branch().frontier() != null) route.choice().park(route.branch().frontier().id(), route.runState().result(), route.branch().frontier().target());
            else route.branchControl().postpone(route.runState().result());
            route.branchControl().clearBranch();
            route.branch().clearLegRefusal();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
