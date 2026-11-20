package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;

public final class HunterAbandonReusedPortal extends Action {
    private final HunterCheckContext check;

    public HunterAbandonReusedPortal(HunterCheckContext check) { super("abandon-unreachable-reused-portal"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            String reason = ctx.bb().get(ctx.owner(), HunterCheckContext.failureKey()).orElse("missing walk failure");
            HunterPortal portal = check.reused().portal();
            check.route().skipMemory().noteFailedPortal(HunterPortalGeometry.portalKey(check.originDimension(), portal));
            check.route().runtime().log("PORTAL_UNREACHABLE check=" + check.id() + " portal=" + portal.id() + " reason=" + reason);
            check.outcome().addFlag("PORTAL_UNREACHABLE");
            check.outcome().flags().remove("REUSED_SOURCE");
            check.reused().lose();
            check.abort("PORTAL_UNREACHABLE: " + reason, HunterCheckRecord.Result.ABORTED);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
