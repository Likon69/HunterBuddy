package com.hunterbuddy.behavior.hunter.route.lead;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineDetour;

public final class HunterLeadLevelReturn extends Action {
    private final HunterRoute route;

    public HunterLeadLevelReturn(HunterRoute route) {
        super("lead-level-return");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        HunterLineDetour detour = route.lineRun().detour();
        if (!detour.popLevel(route.runState().clockTick())) {
            detour.lose("stack-lost");
            return Success.INSTANCE;
        }
        route.branchControl().clearBranch();
        route.acquisition().deferAcquisition();
        return Success.INSTANCE;
    }
}
