package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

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
            HunterSearchTarget refused = route.search().target();
            if (refused.kind() == HunterSearchTarget.Kind.USER_LINE) {
                if ("FLIGHT_FAILED".equals(reason)) route.lineRun().failLineVertex(reason);
                else route.lineRun().skipLineVertex(reason, 0);
                return Success.INSTANCE;
            }
            route.runtime().log("SEARCH_TARGET_REJECTED kind=" + refused.kind() + " id=" + refused.id() + " reason=" + reason);
            route.search().reject(refused);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
