package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterFindNativeLandingFloor;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class HunterReadSeenPortal extends Action {
    private final HunterCheckContext check;

    public HunterReadSeenPortal(HunterCheckContext check) { super("read-seen-portal"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterPortalShape shape = HunterPortalShape.nearby(check.route().world(), HunterPortalGeometry.portalPoint(check.reused().portal()));
            if (shape == null) HunterGonePortal.forget(check);
            else if (HunterPortalAccess.refuted(check.route().world(), check.reused().portal())) refuse(check.reused().portal(), "no-access");
            else readPortal(shape, ctx.sensors());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void refuse(HunterPortal portal, String reason) {
        check.route().skipMemory().noteFailedPortal(HunterPortalGeometry.portalKey(check.originDimension(), portal));
        check.route().runtime().log("PORTAL_REUSE_REFUSED check=" + check.id() + " id=" + portal.id() + " reason=" + reason);
        check.outcome().removeFlag("REUSED_SOURCE");
        check.reused().lose();
    }

    static boolean refusedAsUnlandable(boolean flying, boolean landable) { return flying && !landable; }

    private void readPortal(HunterPortalShape shape, Sensors sensors) {
        HunterPortal known = check.reused().portal();
        HunterGrid grid = check.route().runtime().regions().grid(check.originDimension());
        HunterPortal portal = new HunterPortalFrames(check.route().world(), check.route().runtime()::log, check.route().ownPortals().userPortals())
            .adopt(grid, shape, HunterPortalGeometry.portalPoint(known), known.seenAt());
        if (!known.id().equals(portal.id())) grid.replacePortal(known.id(), portal.id());
        check.reused().reuse(portal);
        if (check.route().ownPortals().userPortals().isUser(check.originDimension(), portal)
            || portal.source() == HunterPortal.Source.OBSERVED && portal.marker() == HunterPortal.Marker.FLOATING) {
            check.reused().lose();
            check.abort("seen portal is excluded", check.returning() ? HunterCheckRecord.Result.FAILED_RETURN : HunterCheckRecord.Result.ABORTED);
            return;
        }
        BlockPos stand = HunterPortalGeometry.supportedStand(shape, sensors.x(), sensors.z(), check.route().world());
        Direction facing = HunterPortalGeometry.facing(shape, stand);
        if (refusedAsUnlandable(sensors.gliding(), HunterFindNativeLandingFloor.landableNear(check.route().world(), stand, facing))) {
            refuse(portal, "no-landing-floor");
            return;
        }
        check.reused().read(shape, stand, facing);
        check.reused().startApproach(check.route().runState().clockTick());
        check.aim().aimAtAgain(stand);
    }
}
