package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterReusedPortalTree;

public final class HunterRequirePortalFlightBudget extends Action {
    private static final int LANDING_MARGIN_TICKS = 400;
    private final HunterCheckContext check;

    public HunterRequirePortalFlightBudget(HunterCheckContext check) { super("require-portal-flight-budget"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        int remaining = Math.min(check.aim().crossingTicks().getAsInt(), check.aim().approachTicks().getAsInt());
        return remaining > HunterReusedPortalTree.REACH_TICKS + LANDING_MARGIN_TICKS ? Success.INSTANCE
            : fail(FailureCode.TIMEOUT, "outer check budget cannot cover the native portal flight and landing margin");
    }
}
