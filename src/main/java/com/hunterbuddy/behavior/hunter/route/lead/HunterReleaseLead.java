package com.hunterbuddy.behavior.hunter.route.lead;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterReleaseLead extends Action {
    private final HunterRoute route;

    public HunterReleaseLead(HunterRoute route) {
        super("release-lead");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        String reason = HunterLeadReturn.exhaustedReason(route);
        if (reason == null) return Success.INSTANCE;
        route.runtime().log("LEAD_UNRESOLVED reason=" + reason + " crossing=" + route.lineRun().detour().crossingId());
        route.lineRun().detour().lose(reason);
        return Success.INSTANCE;
    }
}
