package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterAbandonReusedPortal extends Action {
    private final HunterCheckContext check;

    public HunterAbandonReusedPortal(HunterCheckContext check) { super("abandon-unreachable-reused-portal"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            String reason = ctx.bb().get(ctx.owner(), HunterCheckContext.CHECK_FAILURE).orElse("missing walk failure");
            HunterPortal portal = check.reused.portal();
            check.route.failedPortals.add(HunterPortalGeometry.portalKey(check.originDimension, portal));
            check.route.runtime.log("PORTAL_UNREACHABLE check=" + check.id + " portal=" + portal.id() + " reason=" + reason);
            check.flags.add("PORTAL_UNREACHABLE");
            check.flags.remove("REUSED_SOURCE");
            check.reused.lose();
            if (ctx.sensors().onGround() && HunterGroundBelow.dryFloorUnderfoot(check.route.world)) check.platform.standOn(check.route.world.feet().down());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
