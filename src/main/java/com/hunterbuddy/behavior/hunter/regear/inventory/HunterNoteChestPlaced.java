package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteChestPlaced extends Action {
    private final HunterRoute route;
    private final HunterRegearChest chest;

    public HunterNoteChestPlaced(HunterRoute route, HunterRegearChest chest) {
        super("note-chest-placed");
        this.route = route;
        this.chest = chest;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!chest.present(route.world())) return fail(FailureCode.NOT_CONFIRMED, "no ender chest at " + chest.pos().toShortString() + " after the placement");
            chest.notePlaced();
            route.regear().save(ctx, chest.name() + "-chest-placed");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
