package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterNoteCrossingShift extends Action {
    private final HunterCheckContext check;

    public HunterNoteCrossingShift(HunterCheckContext check) { super("note-crossing-shift"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (check.reuse != null) {
                check.retryPortal = check.reuse;
            }
            String reason = ctx.bb().get(ctx.owner(), HunterCheckContext.CHECK_FAILURE).orElse("missing crossing failure");
            check.route.runtime.log("PORTAL_SHIFT check=" + check.id + " attempt=" + (++check.attempt + 1) + " reason=" + reason);
            check.drop.clear();
            check.platform = null;
            check.site = null;
            check.target = null;
            check.reuse = null;
            check.reuseShape = null;
            check.stand = null;
            check.normal = null;
            check.atArea = false;
            check.siteReached = false;
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
