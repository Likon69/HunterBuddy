package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterReadSeenPortal extends Action {
    private final HunterCheckContext check;

    public HunterReadSeenPortal(HunterCheckContext check) { super("read-seen-portal"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterPortalShape shape = HunterPortalShape.nearby(check.route.world, HunterPortalGeometry.portalPoint(check.reused.portal()));
            if (shape == null) forgetGonePortal();
            else readPortal(shape, ctx.sensors());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void forgetGonePortal() {
        HunterPortal gone = check.reused.portal();
        check.route.failedPortals.add(HunterPortalGeometry.portalKey(check.originDimension, gone));
        check.route.runtime.log("PORTAL_GONE check=" + check.id + " portal=" + gone.id());
        check.flags.add("PORTAL_GONE");
        check.flags.add("PORTAL_UNREACHABLE");
        check.route.runtime.log("PORTAL_UNREACHABLE check=" + check.id + " portal=" + gone.id() + " reason=portal disappeared");
        check.flags.remove("REUSED_SOURCE");
        check.reused.lose();
        check.abort("PORTAL_UNREACHABLE: seen portal disappeared", HunterCheckRecord.Result.ABORTED);
    }

    private void readPortal(HunterPortalShape shape, Sensors sensors) {
        HunterPortal known = check.reused.portal();
        HunterGrid grid = check.route.runtime.regions().grid(check.originDimension);
        HunterPortal portal = new HunterPortalFrames(check.route.world, check.route.runtime::log, check.route.userPortals)
            .adopt(grid, shape, HunterPortalGeometry.portalPoint(known), known.seenAt());
        if (!known.id().equals(portal.id())) grid.removePortal(known.id());
        check.reused.reuse(portal);
        if (check.route.userPortals.isUser(check.originDimension, portal)
            || portal.source() == HunterPortal.Source.OBSERVED && portal.marker() == HunterPortal.Marker.FLOATING) {
            check.reused.lose();
            check.abort("seen portal is excluded", check.returning() ? HunterCheckRecord.Result.FAILED_RETURN : HunterCheckRecord.Result.ABORTED);
            return;
        }
        BlockPos stand = HunterPortalGeometry.supportedStand(shape, sensors.x(), sensors.z(), check.route.world);
        check.reused.read(shape, stand, HunterPortalGeometry.facing(shape, stand));
        check.reused.startApproach(check.route.clockTick);
        check.aim.aimAtAgain(stand);
    }
}
