package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.Arrays;

public final class HunterNoteFlightFailure extends Action {
    private final HunterRoute route;

    public HunterNoteFlightFailure(HunterRoute route) {
        super("note-flight-failure");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.flightFailure = route.failure(ctx);
            route.flightFailureCode = codeOf(route.flightFailure);
            route.noteFailure(ctx, "FLIGHT");
            route.noteInventoryFull();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private static FailureCode codeOf(String recorded) {
        return Arrays.stream(FailureCode.values()).filter(code -> recorded.startsWith(code.name() + ": ")).findFirst().orElse(null);
    }
}
