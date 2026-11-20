package com.hunterbuddy.behavior.hunter.regear.session;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteRegearFailure extends Action {
    private final HunterRoute route;
    private final String label;

    public HunterNoteRegearFailure(HunterRoute route, String name, String label) {
        super(name);
        this.route = route;
        this.label = label;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.runState().noteFailure(ctx, label);
            route.regear().fail(ctx, route.runState().failure(ctx));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
