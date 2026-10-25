package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterChooseRegearAirTarget extends Action {
    private final HunterRoute route;

    public HunterChooseRegearAirTarget(HunterRoute route) { super("choose-next-regear-air-cell"); this.route = route; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var here = HunterDropPhysics.Motion.of(ctx.sensors()).feet();
            var regear = route.regear;
            regear.airTargets.add(here);
            regear.airTarget = new HunterCrossingTargets(route.runtime.regions().grid(), route.dimension(), route.navigation.trailChunks(), route.world)
                .shiftTarget(here, regear.airTargets, route.heading, here.getY());
            if (regear.airTarget == null) return fail(FailureCode.UNREACHABLE, "no next regear cell on the trail");
            regear.drop.clear();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
