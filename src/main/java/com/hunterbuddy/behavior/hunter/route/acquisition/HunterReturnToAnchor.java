package com.hunterbuddy.behavior.hunter.route.acquisition;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMoveKind;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMovement;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;

public final class HunterReturnToAnchor extends Action {
    private final HunterRoute route;
    private final HunterMovement arrival;

    public HunterReturnToAnchor(HunterRoute route) {
        super("return-to-anchor");
        this.route = route;
        arrival = route.movement();
        limit(route.settings().integer("transition-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        arrival.reset();
        route.navigation().paths().forget();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            Long anchor = route.acquisition().anchorReturn();
            if (anchor == null) return Success.INSTANCE;
            if (arrival.reached(route.navigation().point(anchor, ctx.sensors().feetY()), HunterMoveKind.RETURN)) {
                route.acquisition().clearAnchorReturn();
                route.trailProgressTracker().resetTrailProgress();
                route.runtime().log("ANCHOR_REACHED x=" + HunterCell.x(anchor) + " z=" + HunterCell.z(anchor) + " closest=" + arrival.closest());
                return Success.INSTANCE;
            }
            HunterPathResult<Long> waypoint = route.navigation().travelWaypoint(anchor, "ANCHOR_PATH x=" + HunterCell.x(anchor) + " z=" + HunterCell.z(anchor));
            if (waypoint instanceof HunterPathResult.Pending<Long>) return new Running("waiting for the known-terrain field toward the trail anchor");
            route.movement().aim(waypoint.require(), ctx);
            return new Running("returning to the last trail anchor over known terrain");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
    @Override
    protected void onActionStop(TickContext ctx, com.hunterbuddy.behavior.core.result.ExitReason reason) {
        if (reason == com.hunterbuddy.behavior.core.result.ExitReason.FAILED || reason == com.hunterbuddy.behavior.core.result.ExitReason.FAULT) route.movement().missed();
    }

}
