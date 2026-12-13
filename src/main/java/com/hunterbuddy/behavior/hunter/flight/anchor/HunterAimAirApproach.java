package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterAimAirApproach extends Action {
    private final HunterAirApproach approach;

    public HunterAimAirApproach(HunterAirApproach approach) { super("aim-air-approach-carrot"); this.approach = approach; }

    @Override
    protected void onActionStart(TickContext ctx) { approach.reset(); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!approach.targetAllowed()) return fail(FailureCode.REFUSED, "flight target outside area");
            approach.aim(ctx.sensors());
            if (approach.dataSearchOffTrail()) {
                return fail(FailureCode.REFUSED, "data search flight command is not on a straight line over the trail");
            }
            return Success.INSTANCE;
        } catch (RuntimeException ex) {
            return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()));
        }
    }
}
