package com.hunterbuddy.behavior.hunter.flight.recovery;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterRetryAfterFlightFailure extends Action {
    private final HunterRoute route;

    public HunterRetryAfterFlightFailure(HunterRoute route) {
        super("retry-after-flight-failure");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (route.flightRecovery().flightFailureCode() == FailureCode.PREEMPTED || route.flightRecovery().flightFailureCode() == FailureCode.TAKEOFF_FAILED) {
                route.runtime().log("FLIGHT_RETRY reason=" + route.flightRecovery().flightFailure());
            } else if (route.branch().frontier() != null) {
                route.choice().park(route.branch().frontier().id(), "flight failed: " + route.flightRecovery().flightFailure(), route.branch().frontier().target());
                route.branchControl().clearBranch();
            } else route.runtime().log("FLIGHT_RETRY reason=" + route.flightRecovery().flightFailure());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
