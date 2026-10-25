package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterRetryAfterFlightFailure extends Action {
    private final HunterRoute route;

    public HunterRetryAfterFlightFailure(HunterRoute route) {
        super("retry-after-flight-failure");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (route.flightFailureCode == FailureCode.PREEMPTED || route.flightFailureCode == FailureCode.TAKEOFF_FAILED) {
                route.runtime.log("FLIGHT_RETRY reason=" + route.flightFailure);
            } else if (route.frontier != null) {
                route.choice.park(route.frontier.id(), "flight failed: " + route.flightFailure, route.frontier.target());
                route.clearBranch();
            } else route.runtime.log("FLIGHT_RETRY reason=" + route.flightFailure);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
