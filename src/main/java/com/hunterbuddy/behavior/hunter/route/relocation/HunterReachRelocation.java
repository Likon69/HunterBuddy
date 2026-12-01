package com.hunterbuddy.behavior.hunter.route.relocation;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMoveKind;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

import java.util.Objects;

final class HunterReachRelocation extends Action {
    private final HunterRoute route;
    private final HunterAirApproach approach;

    HunterReachRelocation(HunterRoute route, HunterAirApproach approach) {
        super("reach-relocation-point");
        this.route = route;
        this.approach = approach;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            boolean reached = approach.passed(ctx.sensors()) || route.movement().reached(route.regear().relocation().target(), HunterMoveKind.TRANSIT);
            return reached ? Success.INSTANCE : new Running("flying to the relocation point");
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
