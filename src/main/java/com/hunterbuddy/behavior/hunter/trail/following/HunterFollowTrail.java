package com.hunterbuddy.behavior.hunter.trail.following;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.trail.map.HunterMapView;

public final class HunterFollowTrail extends Action {
    private final HunterRoute route;

    public HunterFollowTrail(HunterRoute route) {
        super("follow-trail");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (route.branch().modernTrail() == null) return fail(FailureCode.REFUSED, "no trail follower");
            HunterMapView view = route.branch().modernTrail().view();
            route.trailObservation().noteTrailEnd(route.trailObservation().viewEndCause());
            if (view == null || view.lost()) return new Running("waiting for a visible modern trail target");
            route.branch().modernTrail().noteVisibleFollow();
            route.branch().modernTrail().noteFollow(ctx, route.navigation().highways(), route.session().dimension());
            route.movement().aim(view.target(), ctx);
            route.branch().followHeading(route.branch().modernTrail().turn());
            if (view.anchor() != null && !view.anchor().equals(route.branch().lastKnown())) {
                route.branch().noteLastKnown(view.anchor());
                if (!route.acquisition().hasEraAnchor(route.branch().lastKnown())) route.acquisition().rememberEraAnchor(route.branch().lastKnown());
                while (route.acquisition().eraAnchorCount() > 16) route.acquisition().forgetFirstEraAnchor();
            }
            return new Running("following the center of the visible connected trail");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
