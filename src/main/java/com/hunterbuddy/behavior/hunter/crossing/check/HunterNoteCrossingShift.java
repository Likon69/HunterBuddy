package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalGeometry;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import net.minecraft.util.math.BlockPos;

public final class HunterNoteCrossingShift extends Action {
    private final HunterCheckContext check;

    public HunterNoteCrossingShift(HunterCheckContext check) { super("note-crossing-shift"); this.check = check; }

    private void rejoinLitPortal() {
        HunterPortalShape lit = check.portalState().sourcePortal();
        if (lit == null || check.reused().present() || check.sourcePortalOut()) return;
        BlockPos base = lit.base();
        check.reused().reuse(new HunterPortal(HunterPortalGeometry.frameId(lit), base.getX(), base.getY(), base.getZ(), HunterPortal.Source.OWN, check.startedAt()));
        check.route().runtime().log("PORTAL_REJOIN check=" + check.id() + " portal=" + HunterPortalGeometry.frameId(lit));
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            long now = System.nanoTime();
            if (!check.aim().shiftReady(now)) return new Running("waiting before the next crossing shift");
            String reason = ctx.bb().get(ctx.owner(), HunterCheckContext.failureKey()).orElse("missing crossing failure");
            rejoinLitPortal();
            check.reused().carryToNextAttempt();
            check.aim().shift(now);
            check.route().runtime().log("PORTAL_SHIFT check=" + check.id() + " attempt=" + check.aim().attemptNumber() + " reason=" + reason);
            check.route().runtime().log("CROSSING_DIAG phase=shift attempt=" + check.aim().attemptNumber() + " " + check.aim().takeDiag(reason));
            check.drop().clear();
            check.route().passage().clear();
            check.platform().leave();
            check.resetShiftSite();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
