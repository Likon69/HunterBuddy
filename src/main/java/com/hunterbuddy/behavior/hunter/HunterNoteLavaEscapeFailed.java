package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterNoteLavaEscapeFailed extends Action {
    private final HunterRoute route;

    public HunterNoteLavaEscapeFailed(HunterRoute route) {
        super("note-lava-escape-failed");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.noteFailure(ctx, "LAVA_ESCAPE");
            if (route.lava.noteEscapeFailed() && route.end == null) {
                route.end = new HunterRouteEnd(HunterRouteEnd.Kind.STUCK, HunterLavaHazard.ESCAPE_FAILED_REASON);
            }
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
