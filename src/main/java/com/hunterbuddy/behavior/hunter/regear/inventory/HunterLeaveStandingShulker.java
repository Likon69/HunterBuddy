package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterLeaveStandingShulker extends Action {
    private final HunterRoute route;

    public HunterLeaveStandingShulker(HunterRoute route) {
        super("leave-standing-shulker");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear();
            if (regear.shulkerStanding()) route.runtime().log("REGEAR_SHULKER_LEFT supply shulker could not be recovered at " + regear.shulker().pos().toShortString());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
