package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterSwitchRouteDimension extends Action {
    private final HunterCheckContext check;

    public HunterSwitchRouteDimension(HunterCheckContext check) { super("switch-route-dimension"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterDimension current = HunterDimension.from(check.route.world.identity().dimensionKey());
            if (current != check.targetDimension) return fail(FailureCode.NOT_CONFIRMED, "crossing destination dimension changed before route switch");
            if (current != check.route.dimension()) check.route.switchDimension(current);
            check.route.clearBranch();
            check.route.acquired = false;
            check.route.arrival = true;
            check.route.runtime.log("SKIP_CROSSED from=" + check.originDimension + " to=" + current + " node=" + check.node
                + " result=" + (check.result == HunterCheckRecord.Result.LINKED_EXISTING_PORTAL ? "LINKED" : "CREATED"));
            ctx.progress("hunter skip crossed=" + check.node);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
