package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterReusedPortalTree;
import net.minecraft.util.math.BlockPos;

public final class HunterAwaitPortalLanding extends Action {
    private static final int LANDING_RANGE = 32;
    private final HunterCheckContext check;

    public HunterAwaitPortalLanding(HunterCheckContext check) { super("await-reused-portal-landing"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (check.insideReusedPortal()) return Success.INSTANCE;
        if (!ctx.sensors().onGround() || ctx.sensors().gliding()) return new Running("waiting for native portal landing");
        BlockPos stand = check.reused().stand();
        double distance = Math.sqrt(stand.getSquaredDistance(ctx.sensors().x() - 0.5, ctx.sensors().y(), ctx.sensors().z() - 0.5));
        check.route().runtime().log("PORTAL_LANDING check=" + check.id() + " distance=" + distance);
        if (ctx.sensors().feetY() != stand.getY()) return fail(FailureCode.UNREACHABLE, "portal landing missed the frame level");
        if (check.reused().approachTicks(ctx.tick()) >= HunterReusedPortalTree.REACH_TICKS) return fail(FailureCode.TIMEOUT, "portal approach expired before landing");
        return distance <= LANDING_RANGE ? Success.INSTANCE : fail(FailureCode.UNREACHABLE, "portal landing exceeds permitted distance");
    }
}
