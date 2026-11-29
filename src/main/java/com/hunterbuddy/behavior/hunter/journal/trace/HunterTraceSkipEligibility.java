package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterTraceSkipEligibility extends Action {
    private final HunterRoute route;
    private String last = "";

    public HunterTraceSkipEligibility(HunterRoute route) {
        super("trace-skip-eligibility");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (!route.pilot().userCrossingAwaiting()) {
            last = "";
            return new Running("no crossing order is waiting for a skip");
        }
        String cause = firstFalse();
        if (!cause.equals(last)) route.runtime().log("SKIP_ELIGIBILITY cause=" + cause);
        last = cause;
        return new Running("tracing why the ordered crossing is not selected");
    }

    private String firstFalse() {
        if (!route.acquisition().trailAcquired()) return "trail-not-acquired";
        if (route.pilot().guidedFlight()) return "guided-flight";
        if (route.crossingRun().crossingHold().stayAfterUserCrossing()) return "stay-after-user-crossing";
        if (route.lineRun().lineActive()) return "line-active";
        if (!route.branch().noCurrentBranch()) return "current-branch";
        return "later-criterion";
    }
}
