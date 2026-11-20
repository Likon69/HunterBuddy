package com.hunterbuddy.behavior.hunter.trail.following;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.branches.HunterEndCause;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.trail.map.HunterMapView;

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
            route.trailObservation().observeVisibleTrail(ctx, route.branchControl()::retrySeed, route.branchControl()::reengageBranch);
            route.branch().noteTrailProgress(ctx);
            if (route.movement().nativeMode() && route.movement().flightPlan() != null) {
                route.movement().flightPlan().pilot().observe(ctx);
                noteFollow(ctx);
            }
            return new Running("hunter route " + route.branch().stage());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void noteFollow(TickContext ctx) {
        if (route.selection().active()) return;
        if (!route.branch().following() || route.branch().modernTrail() == null) return;
        HunterMapView view = route.branch().modernTrail().view();
        route.trailObservation().noteTrailEnd(route.trailObservation().nativeEndConfirmed() ? route.trailObservation().viewEndCause() : HunterEndCause.CONTINUES);
        if (view == null || view.lost()) return;
        route.branch().modernTrail().noteVisibleFollow();
        route.branch().modernTrail().noteFollow(ctx, route.navigation().highways(), route.session().dimension());
        route.branch().followHeading(route.branch().modernTrail().turn());
        if (view.anchor() != null && !view.anchor().equals(route.branch().lastKnown())) {
            route.branch().noteLastKnown(view.anchor());
            if (!route.acquisition().hasEraAnchor(route.branch().lastKnown())) route.acquisition().rememberEraAnchor(route.branch().lastKnown());
            while (route.acquisition().eraAnchorCount() > 16) route.acquisition().forgetFirstEraAnchor();
        }
    }
}
