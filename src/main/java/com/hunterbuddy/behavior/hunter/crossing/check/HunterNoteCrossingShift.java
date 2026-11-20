package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterNoteCrossingShift extends Action {
    private final HunterCheckContext check;

    public HunterNoteCrossingShift(HunterCheckContext check) { super("note-crossing-shift"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            long now = System.nanoTime();
            if (!check.aim().shiftReady(now)) return new Running("waiting before the next crossing shift");
            String reason = ctx.bb().get(ctx.owner(), HunterCheckContext.failureKey()).orElse("missing crossing failure");
            check.reused().carryToNextAttempt();
            check.aim().shift(now);
            check.route().runtime().log("PORTAL_SHIFT check=" + check.id() + " attempt=" + check.aim().attemptNumber() + " reason=" + reason);
            check.route().runtime().log("CROSSING_DIAG phase=shift attempt=" + check.aim().attemptNumber() + " " + check.aim().takeDiag(reason));
            check.drop().clear();
            check.platform().leave();
            check.resetShiftSite();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
