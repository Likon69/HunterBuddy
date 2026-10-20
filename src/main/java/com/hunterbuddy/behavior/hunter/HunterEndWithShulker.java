package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterEndWithShulker extends Action {
    private final HunterRoute route;

    public HunterEndWithShulker(HunterRoute route) {
        super("end-with-standing-shulker");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear;
            if (!regear.shulkerStanding()) return Success.INSTANCE;
            String reason = "supply shulker could not be recovered at " + regear.shulker.pos().toShortString();
            route.end = new HunterRouteEnd(HunterRouteEnd.Kind.NO_RESOURCES, reason);
            route.runtime.log("REGEAR_SHULKER_STUCK " + reason);
            return new Running("ending on the spot with the supply shulker standing");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
