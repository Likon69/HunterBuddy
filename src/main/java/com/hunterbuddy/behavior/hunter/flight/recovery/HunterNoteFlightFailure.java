package com.hunterbuddy.behavior.hunter.flight.recovery;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;

public final class HunterNoteFlightFailure extends Action {
    private final HunterRoute route;

    public HunterNoteFlightFailure(HunterRoute route) {
        super("note-flight-failure");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.flightRecovery().noteFlightFailure(route.runState().failure(ctx));
            var failure = RecordFailure.recorded(ctx, HunterRunState.failureKey());
            route.flightRecovery().noteFlightFailureCode(failure == null ? FailureCode.FAULT : failure.code());
            if (route.movement().nativeMode() && !route.pilot().endMode()) route.pilot().noteFlightFailure();
            route.runState().noteFailure(ctx, this, "FLIGHT");
            route.regear().triggers().noteInventoryFull();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

}
