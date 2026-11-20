package com.hunterbuddy.behavior.hunter.flight.lava;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteLavaExit extends Action {
    private final HunterRoute route;
    private final HunterLavaExit method;

    public HunterNoteLavaExit(HunterRoute route, HunterLavaExit method) {
        super("note-lava-exit-method(" + method + ")");
        this.route = route;
        this.method = method;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.lava().noteEscapeMethod(method);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
