package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterChooseCrossingTarget extends Action {
    private final HunterCheckContext check;

    public HunterChooseCrossingTarget(HunterCheckContext check) { super("choose-crossing-target"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var route = check.route;
            HunterGrid grid = route.runtime.regions().grid(check.originDimension);
            HunterTrailChunks trail = route.navigation.trailChunks();
            if (check.triedTargets.isEmpty()) {
                check.flightY = check.originDimension == HunterDimension.NETHER ? Math.clamp(ctx.sensors().feetY(), 40, 116) : ctx.sensors().feetY();
                check.arrivalHeading = Math.hypot(ctx.sensors().velocityX(), ctx.sensors().velocityZ()) > 0.05
                    ? Math.atan2(ctx.sensors().velocityZ(), ctx.sensors().velocityX()) : route.heading;
            }
            check.reuse = check.retryPortal;
            check.retryPortal = null;
            if (check.reuse == null && check.returning()) {
                HunterPortal returning = new HunterPortal("return:" + check.returnCrossing.id(), check.source.x(), check.source.y(), check.source.z(),
                    HunterPortal.Source.OWN, check.startedAt);
                if (!route.failedPortals.contains(HunterAirCrossing.portalKey(check.originDimension, returning))) check.reuse = returning;
            }
            if (check.reuse == null) check.reuse = HunterAirCrossing.choosePortal(grid, check.originDimension, check.source, route.failedPortals, trail);
            if (check.reuse != null) {
                check.target = new BlockPos(HunterAirCrossing.portalPoint(check.reuse).getX(), check.flightY, HunterAirCrossing.portalPoint(check.reuse).getZ());
                check.flags.add("REUSED_SOURCE");
                route.runtime.log("PORTAL_REUSED check=" + check.id + " portal=" + check.reuse.id()
                    + " distance=" + HunterAirCrossing.portalDistance(check.source, check.reuse)
                    + " trail=" + HunterAirCrossing.trailDistance(grid, check.originDimension, check.reuse, trail));
            } else {
                int y = check.flightY;
                if (check.originDimension == HunterDimension.NETHER) y = Math.max(40, y);
                boolean sourceOnTrail = check.attempt == 0
                    && trail.allowed(grid, check.originDimension, check.source.block().getX() >> 4, check.source.block().getZ() >> 4);
                check.target = sourceOnTrail ? new BlockPos(check.source.block().getX(), y, check.source.block().getZ())
                    : HunterAirCrossing.shiftTarget(grid, check.originDimension, check.source.block(), check.triedTargets, check.arrivalHeading, y, trail);
                if (check.target == null) return fail(FailureCode.UNREACHABLE, "no untried crossing cell on the trail");
            }
            check.triedTargets.add(check.target);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
