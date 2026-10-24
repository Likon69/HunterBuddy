package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterAbandonCurrentTarget extends Action {
    private final HunterRoute route;

    public HunterAbandonCurrentTarget(HunterRoute route) {
        super("abandon-current-target");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (route.frontier != null) {
                route.choice.park(route.frontier.id(), "flight failed: " + route.flightFailure, route.frontier.target());
                route.clearBranch();
            } else route.endBranch("flight failed: " + route.flightFailure, false, HunterEndPlace.NONE, ctx);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
