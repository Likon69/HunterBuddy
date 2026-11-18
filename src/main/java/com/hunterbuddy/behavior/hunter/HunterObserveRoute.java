package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterObserveRoute extends Action {
    private final HunterRoute route;

    public HunterObserveRoute(HunterRoute route) {
        super("observe-route");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.refresh(ctx.tick());
            route.observeVisibleTrail(ctx);
            route.noteTrailProgress(ctx);
            if (route.nativeMode() && route.flightPlan != null) {
                route.flightPlan.observer.accept(ctx);
                noteFollow(ctx);
            }
            return new Running("hunter route " + route.stage());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void noteFollow(TickContext ctx) {
        if (route.selection.active()) return;
        if (!route.following() || route.modernTrail == null) return;
        HunterMapView view = route.modernTrail.view();
        route.noteTrailEnd(route.pilot.endConfirmed() ? route.viewEndCause() : HunterEndCause.CONTINUES);
        if (view == null || view.lost()) return;
        route.modernTrail.noteVisibleFollow();
        route.modernTrail.noteFollow(ctx, route.highways, route.dimension());
        route.heading = route.modernTrail.turn();
        if (view.anchor() != null && !view.anchor().equals(route.lastKnown)) {
            route.lastKnown = view.anchor();
            if (!route.eraAnchors.contains(route.lastKnown)) route.eraAnchors.addLast(route.lastKnown);
            while (route.eraAnchors.size() > 16) route.eraAnchors.removeFirst();
        }
    }
}
