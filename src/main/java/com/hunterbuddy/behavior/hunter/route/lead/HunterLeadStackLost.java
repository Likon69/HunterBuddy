package com.hunterbuddy.behavior.hunter.route.lead;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterLeadStackLost extends Action {
    private final HunterRoute route;

    public HunterLeadStackLost(HunterRoute route) {
        super("lead-stack-lost");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        route.lineRun().detour().lose("stack-lost");
        return Success.INSTANCE;
    }
}
