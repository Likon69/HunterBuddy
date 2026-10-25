package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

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
            if (route.modernTrail == null) return fail(FailureCode.REFUSED, "no trail follower");
            HunterVisibleTrail view = route.modernTrail.view();
            route.noteTrailEnd(route.viewEndCause());
            if (view == null || view.lost()) return new Running("waiting for a visible modern trail target");
            route.modernTrail.noteVisibleFollow();
            if (view.end() != null) route.lastViewEnd = view.end();
            route.modernTrail.noteFollow(ctx, route.highways, route.dimension());
            route.aim(view.target(), ctx);
            route.heading = route.modernTrail.turn();
            if (view.anchor() != null && !view.anchor().equals(route.lastKnown)) {
                route.lastKnown = view.anchor();
                if (!route.eraAnchors.contains(route.lastKnown)) route.eraAnchors.addLast(route.lastKnown);
                while (route.eraAnchors.size() > 16) route.eraAnchors.removeFirst();
                HunterGrid grid = route.runtime.regions().grid();
                HunterSegment nearest = route.navigation.nearest(grid, route.dimension(), HunterCell.x(route.lastKnown), HunterCell.z(route.lastKnown),
                    route.heading, route.tuning(), ChunkEra.OLD_112);
                if (nearest != null) route.segment = nearest;
            }
            return new Running("following the center of the visible connected trail");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
