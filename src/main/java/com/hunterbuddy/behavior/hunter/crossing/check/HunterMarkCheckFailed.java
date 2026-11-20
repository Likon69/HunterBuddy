package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;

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
            String failure = ctx.bb().get(ctx.owner(), HunterCheckContext.failureKey()).orElse("FAULT: missing check failure");
            var typed = RecordFailure.recorded(ctx, HunterCheckContext.failureKey());
            check.markFailure(typed, stage, failure, result);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
