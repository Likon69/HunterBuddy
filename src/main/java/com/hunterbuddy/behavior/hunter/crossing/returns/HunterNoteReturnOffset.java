package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;

public final class HunterNoteReturnOffset extends Action {
    private final HunterCheckContext check;

    public HunterNoteReturnOffset(HunterCheckContext check) {
        super("note-return-offset");
        this.check = check;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (check.journey().returnArrival() == null) check.journey().observeReturnArrival(check.route());
            check.route().runtime().log("RETURN_OFFSET distance=" + Math.round(check.returnOffsetChunks()) + " crossing=" + check.returnCrossing().id());
            check.route().runtime().log("OFF_TRAIL_EXCEPTION_ENTERED reason=RETURN_OFFSET dim=" + check.returnCrossing().from());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
