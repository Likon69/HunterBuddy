package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteShulkerTaken extends Action {
    private final HunterRoute route;

    public HunterNoteShulkerTaken(HunterRoute route) {
        super("note-shulker-taken");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear();
            if (regear.supply().inInventory()) {
                regear.supply().confirmTaken();
                return Success.INSTANCE;
            }
            regear.supply().noteNotTaken();
            route.runtime().log("REGEAR_SHULKER_NOT_TAKEN returns=" + regear.supply().returns() + "/" + HunterRegear.MAX_SHULKER_RETURNS);
            if (regear.supply().returns() >= HunterRegear.MAX_SHULKER_RETURNS) {
                return fail(FailureCode.NOT_CONFIRMED, "the supply shulker is not in the inventory after " + regear.supply().returns() + " takes");
            }
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
