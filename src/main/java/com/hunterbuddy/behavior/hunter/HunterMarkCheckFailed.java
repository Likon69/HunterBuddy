package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.nodes.RecordFailure;

public final class HunterMarkCheckFailed extends Action {
    private final HunterCheckContext check;
    private final String stage;
    private final HunterCheckRecord.Result result;

    public HunterMarkCheckFailed(HunterCheckContext check, String stage, HunterCheckRecord.Result result) {
        super("mark-check-failed(" + stage + ", " + result + ")");
        this.check = check; this.stage = stage; this.result = result;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            String failure = ctx.bb().get(ctx.owner(), HunterCheckContext.CHECK_FAILURE).orElse("FAULT: missing check failure");
            var typed = RecordFailure.recorded(ctx, HunterCheckContext.CHECK_FAILURE);
            check.budgetAbort = typed != null && typed.code() == FailureCode.BUDGET;
            check.transientAbort = check.budgetAbort || check.unloadedPoint != null;
            check.abort(stage + ": " + failure, result);
            check.failedStage = stage;
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
