package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;

public final class HunterDeferFrontier extends Action {
    private final HunterRoute route;

    public HunterDeferFrontier(HunterRoute route) {
        super("defer-frontier");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            Failure failure = RecordFailure.recorded(ctx, HunterRunState.failureKey());
            route.runState().noteFailure(ctx, this, "TRANSIT");
            boolean line = route.branch().lineReachActive();
            route.branch().endLineReach();
            if (route.branch().frontier() != null && !route.choice().failAreaTransit(route.branch().frontier(), failure != null && failure.code() == FailureCode.TIMEOUT)
                && (failure == null || failure.code() != FailureCode.BUDGET)) {
                route.choice().park(route.branch().frontier().id(), "transit failed: " + route.runState().failure(ctx), route.branch().frontier().target());
                if (line) route.choice().noteFailure(route.branch().frontier().id());
            }
            route.choice().forgetSavedFrontier();
            route.branch().chooseFrontier(null);
            route.movement().clearTarget();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
