package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.mc.inventory.TemporaryEquipment;

public final class HunterConfirmShulkerPlacement extends Action {
    private final HunterRoute route;

    public HunterConfirmShulkerPlacement(HunterRoute route) {
        super("confirm-shulker-placement");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear();
            TemporaryEquipment shulker = regear.supply().shulker();
            if (shulker == null) return fail(FailureCode.REFUSED, "no supply shulker chosen");
            if (shulker.tracked()) return Success.INSTANCE;
            if (!shulker.placementRequested() || !regear.supply().blockPresent()) return fail(FailureCode.CONDITION_FALSE, "no pending shulker placement");
            if (route.world().countMatching(shulker.filter()) != shulker.beforePickup()) return new Running("waiting for shulker placement inventory evidence");
            shulker.placed(ctx, route.outputs().inventory());
            route.outputs().mining().trackTemporaryBlock(shulker.pos());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
