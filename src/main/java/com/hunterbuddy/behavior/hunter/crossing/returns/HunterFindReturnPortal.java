package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;

public final class HunterFindReturnPortal extends Action {
    private final HunterCheckContext check;

    public HunterFindReturnPortal(HunterCheckContext check) { super("find-return-portal"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (ctx.sensors().onGround() && !ctx.sensors().gliding()
                && Math.abs(ctx.sensors().y() - check.journey().source().y()) <= 2
                && Math.hypot(ctx.sensors().x() - check.journey().source().x(), ctx.sensors().z() - check.journey().source().z()) <= 4) {
                if (!check.route().world().loadedRadiusOne()) return new Running("waiting for the return portal area to load");
                check.portalState().noteSourcePortal(HunterPortalShape.nearby(check.route().world(), check.journey().source().block()));
            }
            check.journey().markReturnPortalSearched();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
