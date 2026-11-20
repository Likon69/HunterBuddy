package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterBeginStage extends Action {
    private final HunterCheckContext check;
    private final String stage;

    public HunterBeginStage(HunterCheckContext check, String stage) {
        super("begin-stage(" + stage + ")");
        this.check = check; this.stage = stage;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            check.begin(stage);
            if ("ENTER".equals(stage) && check.route().passage().expect(check.targetDimension())) {
                if (check.journey().departedAt() == 0) check.journey().noteDeparture();
                check.route().runtime().log("PASSAGE_ARMED check=" + check.id() + " target=" + check.targetDimension());
            }
            ctx.progress("hunter portal check stage=" + stage);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
