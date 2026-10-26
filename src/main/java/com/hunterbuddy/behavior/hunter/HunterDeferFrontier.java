package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.Failure;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.nodes.RecordFailure;

public final class HunterDeferFrontier extends Action {
    private final HunterRoute route;

    public HunterDeferFrontier(HunterRoute route) {
        super("defer-frontier");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            Failure failure = RecordFailure.recorded(ctx, HunterRoute.FAILURE);
            route.noteFailure(ctx, "TRANSIT");
            boolean line = route.lineReachActive();
            route.endLineReach();
            if (route.frontier != null && (failure == null || failure.code() != FailureCode.BUDGET)) {
                route.choice.park(route.frontier.id(), "transit failed: " + route.failure(ctx), route.frontier.target());
                if (line) route.choice.noteFailure(route.frontier.id());
            }
            route.choice.forgetSavedFrontier();
            route.frontier = null;
            route.target = null;
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
