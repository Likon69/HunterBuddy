package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterReadSeenPortal extends Action {
    private final HunterCheckContext check;

    public HunterReadSeenPortal(HunterCheckContext check) { super("read-seen-portal"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterPortalShape shape = HunterPortalShape.nearby(check.route.world, HunterAirCrossing.portalPoint(check.reuse));
            if (shape == null) {
                check.route.failedPortals.add(HunterAirCrossing.portalKey(check.originDimension, check.reuse));
                check.route.runtime.log("PORTAL_GONE check=" + check.id + " portal=" + check.reuse.id());
                check.flags.add("PORTAL_GONE");
                check.flags.remove("REUSED_SOURCE");
                check.reuse = null;
                check.target = new BlockPos(check.source.block().getX(), check.flightY, check.source.block().getZ());
                check.triedTargets.add(check.target);
            } else {
                check.reuseShape = shape;
                check.stand = HunterAirCrossing.stand(shape, ctx.sensors().x(), ctx.sensors().z());
                check.normal = HunterAirCrossing.normal(shape, ctx.sensors().x(), ctx.sensors().z());
                var prediction = HunterAirDrop.predict(check.route, ctx.sensors());
                check.target = new BlockPos(check.stand.getX(), (int) Math.ceil(check.stand.getY() - 1 + prediction.fall()), check.stand.getZ());
                if (!check.triedTargets.contains(check.target)) check.triedTargets.add(check.target);
            }
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
