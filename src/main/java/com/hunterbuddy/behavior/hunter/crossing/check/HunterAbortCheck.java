package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterAbortCheck extends Action {
    private final HunterCheckContext check;

    public HunterAbortCheck(HunterCheckContext check) {
        super("abort-check");
        this.check = check;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            check.route().passage().clear();
            if (check.returning() && !check.journey().returned()) check.outcome().noteFailedReturn();
            if (!check.portalState().placed().isEmpty()) check.outcome().addFlag("SOURCE_FRAME_REMAINS");
            check.route().runtime().log("PORTAL_ABORT_PERSIST check=" + check.id() + " reason=" + check.outcome().detail() + " flags=" + check.outcome().flags());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
