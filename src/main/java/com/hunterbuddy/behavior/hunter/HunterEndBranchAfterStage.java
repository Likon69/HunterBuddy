package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterEndBranchAfterStage extends Action {
    private final HunterRoute route;
    private final String stage;

    public HunterEndBranchAfterStage(HunterRoute route, String stage) {
        super("end-branch-after-stage(" + stage + ")");
        this.route = route;
        this.stage = stage;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            String failure = route.failure(ctx);
            route.noteFailure(ctx, stage);
            int colon = failure.indexOf(": ");
            route.endBranch("stage " + stage + ": " + (colon < 0 ? failure : failure.substring(colon + 2)), false, HunterEndPlace.NONE, ctx);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
