package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterReturnToAnchor extends Action {
    private final HunterRoute route;
    private boolean started;

    public HunterReturnToAnchor(HunterRoute route) {
        super("return-to-anchor");
        this.route = route;
        limit(route.settings.integer("transition-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) { started = false; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            Long anchor = route.anchorReturn;
            if (anchor == null) return Success.INSTANCE;
            if (route.distance(anchor) <= 2) {
                route.anchorReturn = null;
                route.resetTrailProgress();
                route.runtime.log("ANCHOR_REACHED x=" + HunterCell.x(anchor) + " z=" + HunterCell.z(anchor));
                return Success.INSTANCE;
            }
            HunterGrid grid = route.runtime.regions().grid();
            double length = route.travelDistance(grid, route.player.x() / 16, route.player.z() / 16, anchor);
            if (Double.isNaN(length)) return new Running("waiting for the known-terrain field toward the trail anchor");
            if (!Double.isFinite(length)) return fail(FailureCode.REFUSED, "trail anchor unreachable over known terrain");
            Long waypoint = route.travelWaypoint(anchor, "ANCHOR_PATH x=" + HunterCell.x(anchor) + " z=" + HunterCell.z(anchor), !started);
            started = true;
            if (waypoint != null) route.aim(waypoint, ctx);
            return new Running("returning to the last trail anchor over known terrain");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
