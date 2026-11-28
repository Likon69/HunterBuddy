package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterReusedPortalTree;
import java.util.function.IntSupplier;

public final class HunterRequirePortalFlightBudget extends Action {
    private static final int LANDING_MARGIN_TICKS = 400;
    private final IntSupplier remaining;

    public HunterRequirePortalFlightBudget(HunterCheckContext check) {
        this(() -> Math.min(check.aim().crossingTicks().getAsInt(), check.aim().approachTicks().getAsInt()));
    }

    private HunterRequirePortalFlightBudget(IntSupplier remaining) { super("require-portal-flight-budget"); this.remaining = remaining; }

    public static HunterRequirePortalFlightBudget forFrame(IntSupplier crossingTicks) { return new HunterRequirePortalFlightBudget(crossingTicks); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        return remaining.getAsInt() > HunterReusedPortalTree.REACH_TICKS + LANDING_MARGIN_TICKS ? Success.INSTANCE
            : fail(FailureCode.TIMEOUT, "outer check budget cannot cover the native portal flight and landing margin");
    }
}
