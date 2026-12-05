package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirLeg;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteMissedCut extends Action {
    private final HunterRoute route;
    private final HunterAirLeg leg;

    public HunterNoteMissedCut(HunterRoute route, HunterAirLeg leg) {
        super("note-missed-cut");
        this.route = route;
        this.leg = leg;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            Sensors sensors = ctx.sensors();
            route.runtime().log("REGEAR_CUT_MISSED gliding=" + sensors.gliding() + " passed=" + leg.approach().passed(sensors) + " stopped=" + leg.watch().stopped()
                + " distance=" + Math.round(leg.approach().distance(sensors)) + " lateral=" + Math.round(leg.approach().lateral(sensors)));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
