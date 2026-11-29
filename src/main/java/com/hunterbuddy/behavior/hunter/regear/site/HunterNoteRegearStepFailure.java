package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterShulkerDrop;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteRegearStepFailure extends Action {
    private static final String MISSED_DROP = "expected drop not found";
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
            route.regear().stepFailed(ctx, this, label);
            if (route.runState().failure(ctx).contains(MISSED_DROP)) HunterShulkerDrop.note(route);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
