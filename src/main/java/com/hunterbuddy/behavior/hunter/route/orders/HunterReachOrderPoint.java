package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMoveKind;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.Objects;
import net.minecraft.util.math.BlockPos;

public final class HunterReachOrderPoint extends Action {
    private final HunterRoute route;
    private final HunterAirApproach approach;
    private boolean legChecked;

    public HunterReachOrderPoint(HunterRoute route, HunterAirApproach approach) {
        super("reach-order-point");
        this.route = route;
        this.approach = approach;
        limit(Integer.MAX_VALUE);
    }

    @Override protected void onActionStart(TickContext ctx) {
        approach.reset();
        legChecked = false;
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            long cell = route.pilot().directOrderCell();
            BlockPos point = route.navigation().point(cell, ctx.sensors().feetY());
            if (!legChecked) {
                legChecked = true;
                if (route.navigation().publicLeg(route.session().dimension(), route.player().feet(), point, route.navigation().tuning())) return refuse("public highway leg refused");
            }
            boolean inView = route.pilot().directOrderInView();
            boolean passed = approach.passed(ctx.sensors());
            boolean signal = inView || passed || route.movement().reached(point, HunterMoveKind.TRANSIT);
            double distance = approach.distance(ctx.sensors());
            Arrival arrival = decide(signal, distance, route.settings().decimal("air-arrival-blocks"), signal && distance > route.settings().decimal("air-arrival-blocks") ? route.pilot().noteDirectFarArrival() : 0);
            if (arrival == Arrival.RETARGET) {
                approach.reset();
                route.runtime().log("FLY_HERE state=retarget reason=arrival signal at " + Math.round(distance) + " blocks");
            }
            if (arrival == Arrival.LAND) {
                HunterOrderedBranchEntry.enter(route, route.pilot().directOrderBranch(), cell, arrivalHeading(ctx, point));
                route.runtime().log("FLY_HERE state=landing reason=" + (inView ? "click in view" : passed ? "point passed" : "point reached"));
                route.pilot().beginDirectLanding();
                return Success.INSTANCE;
            }
            return new Running("flying to the ordered point");
        } catch (OperationFailure ex) { return refuse(ex.getMessage()); }
        catch (RuntimeException ex) { return refuse(Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    enum Arrival { FLY, RETARGET, LAND }

    static Arrival decide(boolean signal, double distance, double radius, int farSignals) {
        if (!signal) return Arrival.FLY;
        if (distance <= radius) return Arrival.LAND;
        return farSignals >= 2 ? Arrival.LAND : Arrival.RETARGET;
    }

    private double arrivalHeading(TickContext ctx, BlockPos point) {
        double heading = approach.heading();
        if (Double.isFinite(heading)) return heading;
        double vx = ctx.sensors().velocityX();
        double vz = ctx.sensors().velocityZ();
        if (Math.hypot(vx, vz) > 0.05) return Math.atan2(vz, vx);
        return Math.atan2(point.getZ() + 0.5 - ctx.sensors().z(), point.getX() + 0.5 - ctx.sensors().x());
    }

    private NodeResult refuse(String reason) {
        route.pilot().finishDirectOrder(HunterOrderState.REFUSED, reason);
        return Success.INSTANCE;
    }
}
