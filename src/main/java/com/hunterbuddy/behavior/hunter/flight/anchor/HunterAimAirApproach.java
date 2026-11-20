package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterAimAirApproach extends Action {
    private final HunterAirApproach approach;

    public HunterAimAirApproach(HunterAirApproach approach) { super("aim-air-approach-carrot"); this.approach = approach; }

    @Override
    protected void onActionStart(TickContext ctx) { approach.reset(); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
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
