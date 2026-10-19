package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterFinishRegearCleanup extends Action {
    private final HunterRoute route;

    public HunterFinishRegearCleanup(HunterRoute route) { super("finish-regear-cleanup"); this.route = route; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear;
            regear.releaseTool();
            boolean shulker = regear.shulker != null && regear.shulker.tracked();
            boolean chest = remaining(regear.service) || remaining(regear.spare);
            if (!shulker && !chest) { regear.done = true; regear.started = false; route.regearRequested = false; }
            else { regear.done = false; regear.started = true; }
            regear.save(ctx, "end-cleanup");
            route.runtime.log("REGEAR_CLEANUP_DONE shulkerRemaining=" + shulker + " chestRemaining=" + chest);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private boolean remaining(HunterRegearChest chest) {
        return chest.pos != null && (!route.world.loaded(chest.pos) || chest.present(route.world));
    }
}
