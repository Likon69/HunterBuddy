package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterNoteShulkerTaken extends Action {
    private final HunterRoute route;

    public HunterNoteShulkerTaken(HunterRoute route) {
        super("note-shulker-taken");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear;
            if (regear.shulkerInInventory()) {
                regear.shulkerReturns = 0;
                return Success.INSTANCE;
            }
            regear.shulkerReturns++;
            route.runtime.log("REGEAR_SHULKER_NOT_TAKEN returns=" + regear.shulkerReturns + "/" + HunterRegear.MAX_SHULKER_RETURNS);
            if (regear.shulkerReturns >= HunterRegear.MAX_SHULKER_RETURNS) {
                return fail(FailureCode.NOT_CONFIRMED, "the supply shulker is not in the inventory after " + regear.shulkerReturns + " takes");
            }
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
