package com.hunterbuddy.behavior.hunter.regear.session;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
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
            route.runState().noteFailure(ctx, this, label);
            route.regear().fail(ctx, route.runState().failure(ctx));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
