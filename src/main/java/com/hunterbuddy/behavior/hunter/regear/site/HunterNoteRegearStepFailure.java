package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteRegearStepFailure extends Action {
    private final HunterRoute route;
    private final String label;

    public HunterNoteRegearStepFailure(HunterRoute route, String label) {
        super("note-regear-step-failure");
        this.route = route;
        this.label = label;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.regear().stepFailed(ctx, label);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
