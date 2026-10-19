package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterMarkPersistFailed extends Action {
    private final HunterCheckContext check;

    public HunterMarkPersistFailed(HunterCheckContext check) {
        super("mark-persist-failed");
        this.check = check;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            String failure = ctx.bb().get(ctx.owner(), HunterCheckContext.CHECK_FAILURE).orElse("FAULT: missing check failure");
            check.fatal = true;
            check.persistFailed = true;
            check.route.result = "portal check could not persist: " + failure;
            check.detail = check.route.result;
            check.flags.add("PERSIST_FAILED");
            check.route.runtime.log("PORTAL_PERSIST_FAILED reason=" + check.route.result);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
