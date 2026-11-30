package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;

public final class HunterFindReturnPortal extends Action {
    private static final double SOURCE_HEIGHT_BLOCKS = 2;
    private static final double SOURCE_REACH_BLOCKS = 4;
    private final HunterCheckContext check;

    public HunterFindReturnPortal(HunterCheckContext check) { super("find-return-portal"); this.check = check; }

    static boolean standsAtSource(Sensors sensors, HunterCheckPoint source) {
        return sensors.onGround() && !sensors.gliding() && Math.abs(sensors.y() - source.y()) <= SOURCE_HEIGHT_BLOCKS
            && Math.hypot(sensors.x() - source.x(), sensors.z() - source.z()) <= SOURCE_REACH_BLOCKS;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (check.route().acquisition().noTraceReturnPending()) return findForNoTraceReturn(ctx.sensors());
            if (standsAtSource(ctx.sensors(), check.journey().source())) {
                if (!check.route().world().loadedRadiusOne()) return new Running("waiting for the return portal area to load");
                check.portalState().noteSourcePortal(HunterPortalShape.nearby(check.route().world(), check.journey().source().block()));
            }
            check.journey().markReturnPortalSearched();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private NodeResult findForNoTraceReturn(Sensors sensors) {
        if (sensors.inLava()) return fail(FailureCode.NOT_CONFIRMED, "in lava beside the arrival portal");
        if (!check.route().world().loadedRadiusOne()) return new Running("waiting for the arrival portal area to load");
        HunterPortalShape portal = HunterArrivalPortalKind.portalInReach(check.route());
        if (portal == null) return fail(FailureCode.NOT_CONFIRMED, "no lit arrival portal within " + HunterArrivalPortalKind.ARRIVAL_RADIUS_BLOCKS + " blocks of the arrival");
        if (!sensors.onGround() && !sensors.inWater() && !sensors.submerged()) return new Running("waiting to land beside the arrival portal");
        check.portalState().noteSourcePortal(portal);
        check.journey().markReturnPortalSearched();
        check.route().runtime().log("NO_TRACE_RETURN_PORTAL check=" + check.id() + " onGround=" + sensors.onGround() + " inWater=" + sensors.inWater() + " gliding=" + sensors.gliding());
        return Success.INSTANCE;
    }
}
