package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterScanForTrail extends Action {
    private final HunterRoute route;

    public HunterScanForTrail(HunterRoute route) {
        super("scan-for-modern-trail");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterModernTrail modern = route.modernTrail;
            if (modern == null) return fail(FailureCode.REFUSED, "no modern trail selected");
            modern.beginLoss(ctx.nowMs());
            if (modern.lostFor(ctx.nowMs()) >= route.settings.integer("modern-trail-timeout-ms")) {
                return fail(FailureCode.NO_PROGRESS, "modern trail scan timed out");
            }
            route.heading = modern.scanHeading(ctx.nowMs());
            route.aimModern(ctx);
            return new Running("weaving to find visible trail");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
