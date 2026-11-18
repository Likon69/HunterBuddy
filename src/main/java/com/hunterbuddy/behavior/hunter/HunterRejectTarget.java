package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterRejectTarget extends Action {
    private final HunterRoute route;
    private final String reason;

    public HunterRejectTarget(HunterRoute route, String reason) {
        super("reject-search-target(" + reason + ")");
        this.route = route;
        this.reason = reason;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterSearchTarget refused = route.search.target.get();
            if (refused.kind() == HunterSearchTarget.Kind.USER_LINE) {
                if ("FLIGHT_FAILED".equals(reason)) route.failLineVertex(reason);
                else route.skipLineVertex(reason, 0);
                return Success.INSTANCE;
            }
            route.runtime.log("SEARCH_TARGET_REJECTED kind=" + refused.kind() + " id=" + refused.id() + " reason=" + reason);
            route.search.reject(refused);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
