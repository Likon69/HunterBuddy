package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterEndBranch extends Action {
    private final HunterRoute route;
    private final String reason;
    private final boolean confirmed;
    private final boolean trailEnd;

    public HunterEndBranch(HunterRoute route, String reason, boolean confirmed, boolean trailEnd) {
        super("end-branch(" + confirmed + ", " + reason + ")");
        this.route = route;
        this.reason = reason; this.confirmed = confirmed;
        this.trailEnd = trailEnd;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.endBranch(reason, confirmed, trailEnd, ctx);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
