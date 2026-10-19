package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.function.Supplier;

public final class HunterRefuseCheck extends Action {
    private final HunterCheckContext check;
    private final Supplier<String> reason;

    public HunterRefuseCheck(HunterCheckContext check, Supplier<String> reason) {
        super("refuse-check");
        this.check = check; this.reason = reason;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            String refusal = reason.get();
            check.route.runtime.log("CHECK_REFUSED node=" + check.node + " reason=" + refusal);
            check.route.runtime.regions().grid(HunterDimension.NETHER).checkStats.refused++;
            return fail(FailureCode.REFUSED, refusal);
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
