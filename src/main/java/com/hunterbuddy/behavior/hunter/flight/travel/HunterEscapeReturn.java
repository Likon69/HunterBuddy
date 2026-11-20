package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.trail.following.HunterModernTrail;

public final class HunterEscapeReturn extends Action {
    private final HunterRoute route;
    private final HunterMovement arrival;

    public HunterEscapeReturn(HunterRoute route) {
        super("return-to-modern-approach-start");
        this.route = route;
        arrival = route.movement();
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        arrival.reset();
        HunterModernTrail modern = route.branch().modernTrail();
        boolean resumed = modern.returning();
        modern.beginReturn();
        route.trailProgressTracker().resetTrailProgress();
        double x = ctx.sensors().x();
        double z = ctx.sensors().z();
        route.runtime().log((resumed ? "ESCAPE_RESUME" : "ESCAPE_START") + " n=" + modern.escapes() + " x=" + Math.round(x) + " z=" + Math.round(z)
            + " hw=" + Math.round(route.navigation().highways().distance(route.session().dimension(), x, z)));
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterModernTrail modern = route.branch().modernTrail();
            HunterModernTrail.ApproachStart start = modern.approachStart();
            if (start == null) return fail(FailureCode.NO_OPTION, "modern approach return point disappeared");
            if (arrival.reached(start.position(), HunterMoveKind.ESCAPE)) {
                modern.finishReturn(start.position());
                route.branch().followHeading(modern.steadyHeading());
                route.trailProgressTracker().resetTrailProgress();
                route.runtime().log("ESCAPE_DONE n=" + modern.escapes() + " closest=" + Math.round(arrival.closest()));
                return Success.INSTANCE;
            }
            route.movement().checkFlightPath(start.position());
            route.movement().aim(start.position(), ctx);
            return new Running("returning to the start of a regular highway approach");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
    @Override
    protected void onActionStop(TickContext ctx, com.hunterbuddy.behavior.core.result.ExitReason reason) {
        if (reason == com.hunterbuddy.behavior.core.result.ExitReason.FAILED || reason == com.hunterbuddy.behavior.core.result.ExitReason.FAULT) route.movement().missed();
    }

}
