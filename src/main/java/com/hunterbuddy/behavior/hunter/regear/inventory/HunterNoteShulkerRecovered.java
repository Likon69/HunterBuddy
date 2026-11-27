package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteShulkerRecovered extends Action {
    private final HunterRoute route;

    public HunterNoteShulkerRecovered(HunterRoute route) { super("note-shulker-recovered"); this.route = route; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var shulker = route.regear().supply().shulker();
            shulker.pickedUpShulker(ctx, route.outputs().inventory());
            route.outputs().mining().forgetTemporaryBlock(shulker.pos());
            route.regear().save(ctx, "shulker-picked-up");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
