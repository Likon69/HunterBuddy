package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirLeg;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterNativeCourse;

public final class HunterHandOffToAirApproach extends Action {
    private final HunterCheckContext check;
    private final HunterAirLeg leg;
    private final HunterNativeCourse course;

    public HunterHandOffToAirApproach(HunterCheckContext check, HunterAirLeg leg, HunterNativeCourse course) {
        super("hand-off-to-local-air-approach");
        this.check = check;
        this.leg = leg;
        this.course = course;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            course.flightState().noteLaunched();
            leg.watch().handOff();
            check.route().runtime().log("AIR_APPROACH_HANDOFF check=" + check.id() + " attempt=" + check.aim().attemptNumber()
                + " distance=" + leg.approach().distance(ctx.sensors()));
            return Success.INSTANCE;
        } catch (RuntimeException ex) {
            return fail(FailureCode.FAULT, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()));
        }
    }
}
