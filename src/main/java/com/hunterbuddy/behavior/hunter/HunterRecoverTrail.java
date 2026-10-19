package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterRecoverTrail extends Action {
    private final HunterRoute route;

    public HunterRecoverTrail(HunterRoute route) {
        super("recover-trail");
        this.route = route;
        limit(route.settings.integer("transition-seconds") * 20);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.aim(route.recoverTo, ctx);
            if (route.legRefused) return Success.INSTANCE;
            if (route.distance(route.recoverTo) > 2) return new Running("returning to last known old band");
            HunterGrid grid = route.runtime.regions().grid();
            if (grid == null || !route.navigation.trailInView(grid, route.x(), route.z(), route.vd(), route.era())) route.recoveryPointEmpty = true;
            else {
                route.noOldSince = -1;
                route.gap = 0;
                if (route.reachedTrail(route.recoverTo)) ctx.progress("hunter trail reached=" + route.recoverTo);
                route.recoverTo = null;
                route.gapOrigin = null;
                route.searchIndex = -1;
                route.searchAllObserved = false;
            }
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
