package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public final class HunterSwitchRouteDimension extends Action {
    private final HunterCheckContext check;

    public HunterSwitchRouteDimension(HunterCheckContext check) { super("switch-route-dimension"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterDimension current = HunterDimension.from(check.route().player().dimensionKey());
            if (current != check.targetDimension()) return fail(FailureCode.NOT_CONFIRMED, "crossing destination dimension changed before route switch");
            if (current != check.route().session().dimension()) check.route().sessionKeeper().switchDimension(current);
            check.route().branchControl().clearBranch();
            check.route().acquisition().deferAcquisition();
            check.route().acquisition().noteCrossingArrival(check.node());
            check.route().runtime().log("SKIP_CROSSED from=" + check.originDimension() + " to=" + current + " node=" + check.node()
                + " result=" + (check.outcome().result() == HunterCheckRecord.Result.LINKED_EXISTING_PORTAL ? "LINKED" : "CREATED"));
            ctx.progress("hunter skip crossed=" + check.node());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
