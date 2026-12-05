package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropPhysics;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterChooseRegearAirTarget extends Action {
    private final HunterRoute route;

    public HunterChooseRegearAirTarget(HunterRoute route) { super("choose-next-regear-air-cell"); this.route = route; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var here = HunterDropPhysics.Motion.of(ctx.sensors()).feet();
            var regear = route.regear();
            regear.chooseNextAirTarget(here, HunterDropPhysics.predict(ctx.sensors()).fall());
            if (regear.airTarget() == null) return fail(FailureCode.UNREACHABLE, "no next regear cell on the trail");
            regear.drop().clear();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
