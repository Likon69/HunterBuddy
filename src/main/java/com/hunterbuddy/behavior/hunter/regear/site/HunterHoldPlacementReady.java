package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterPlaceUnderFall;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterHoldPlacementReady extends Action {
    private final HunterRoute route;

    public HunterHoldPlacementReady(HunterRoute route) {
        super("hold-look-down-and-obsidian-slot");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterPlaceUnderFall.holdReady(route, ctx);
            return new Running("holding the look down and the obsidian slot ready");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
