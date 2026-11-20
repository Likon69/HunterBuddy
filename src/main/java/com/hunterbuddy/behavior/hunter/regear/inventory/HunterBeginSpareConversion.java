package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterBeginSpareConversion extends Action {
    private final HunterRoute route;

    public HunterBeginSpareConversion(HunterRoute route) {
        super("begin-spare-conversion");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear();
            if (!regear.spare().running()) {
                regear.spare().clear();
                regear.spare().beginConversion(regear.service().pos() != null ? regear.service().pos() : regear.box().serviceCell());
                route.runtime().log("REGEAR_SPARE_CONVERSION at=" + regear.spare().pos().toShortString() + " enderChests=" + regear.needs().enderChests());
                regear.save(ctx, "spare-conversion-begun");
            }
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
