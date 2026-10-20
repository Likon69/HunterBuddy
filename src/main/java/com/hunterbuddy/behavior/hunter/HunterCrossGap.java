package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterCrossGap extends Action {
    private final HunterRoute route;

    public HunterCrossGap(HunterRoute route) {
        super("cross-gap");
        this.route = route;
        limit(route.settings.integer("transition-seconds") * 20);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            int tolerance = (int) Math.ceil(Math.max(route.tuning().minGap(),
                route.tuning().gapMultiplier() * (route.segment == null ? 0 : route.segment.gapMedian())));
            route.gap = Math.max(0, (int) Math.floor((route.x() - HunterCell.x(route.gapOrigin)) * Math.cos(route.heading)
                + (route.z() - HunterCell.z(route.gapOrigin)) * Math.sin(route.heading)));
            long probe = route.navigation.ahead(route.gapOrigin, route.heading, Math.min(tolerance + 1, route.gap + route.vd()));
            HunterGrid grid = route.runtime.regions().grid();
            HunterBand next = grid == null ? null : route.navigation.center(grid, route.dimension(), HunterCell.x(probe), HunterCell.z(probe),
                route.heading, route.vd(), route.tuning(), route.era());
            if (next != null) {
                long target = next.target(probe);
                route.aim(target, ctx);
                if (route.distance(target) <= 2) {
                    route.lastKnown = next.center();
                    route.gapOrigin = null;
                    route.gap = 0;
                    return Success.INSTANCE;
                }
                return new Running("old continuation visible across gap");
            }
            if (route.gap >= tolerance) { route.searchIndex = 0; route.searchAllObserved = false; return Success.INSTANCE; }
            route.aim(route.navigation.ahead(route.gapOrigin, route.heading, Math.min(tolerance, route.gap + route.vd())), ctx);
            return new Running("continuing on unchanged gap heading within measured tolerance");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
