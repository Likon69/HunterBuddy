package com.hunterbuddy.behavior.hunter.regear.recovery;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterRegearChest;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterFinishRegearCleanup extends Action {
    private final HunterRoute route;

    public HunterFinishRegearCleanup(HunterRoute route) { super("finish-regear-cleanup"); this.route = route; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear();
            regear.releaseTool();
            boolean shulker = regear.supply().standing();
            boolean chest = remaining(regear.service()) || remaining(regear.spare());
            if (!shulker && !chest) { regear.finishCleanup(); route.regear().noteRequested(false); }
            else { regear.resumeCleanup(); }
            regear.save(ctx, "end-cleanup");
            route.runtime().log("REGEAR_CLEANUP_DONE shulkerRemaining=" + shulker + " chestRemaining=" + chest);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private boolean remaining(HunterRegearChest chest) {
        return chest.pos() != null && (!route.world().loaded(chest.pos()) || chest.present(route.world()));
    }
}
