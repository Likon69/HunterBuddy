package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterSearchContinuation extends Action {
    private final HunterRoute route;

    public HunterSearchContinuation(HunterRoute route) {
        super("search-continuation");
        this.route = route;
        limit(route.settings.integer("transition-seconds") * 20);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterGrid grid = route.runtime.regions().grid();
            int vd = route.vd();
            int tolerance = (int) Math.ceil(Math.max(route.tuning().minGap(),
                route.tuning().gapMultiplier() * (route.segment == null ? 0 : route.segment.gapMedian())));
            long base = route.navigation.ahead(route.gapOrigin, route.heading, tolerance);
            boolean allKnown = true;
            for (int forward = 1; forward <= 2 * vd; forward++) {
                long probe = route.navigation.ahead(base, route.heading, forward);
                HunterBand continuation = route.navigation.center(grid, route.dimension(), HunterCell.x(probe), HunterCell.z(probe),
                    route.heading, vd, route.tuning(), route.era());
                if (continuation != null) {
                    long target = continuation.target(probe);
                    route.aim(target, ctx);
                    if (route.distance(target) <= 2) {
                        route.lastKnown = continuation.center();
                        route.gap = 0;
                        route.gapOrigin = null;
                        route.searchIndex = -1;
                        route.searchAllObserved = false;
                        return Success.INSTANCE;
                    }
                    return new Running("reaching measured lateral continuation");
                }
                for (int lateral = -vd; lateral <= vd; lateral++) {
                    int x = (int) Math.round(HunterCell.x(probe) - Math.sin(route.heading) * lateral);
                    int z = (int) Math.round(HunterCell.z(probe) + Math.cos(route.heading) * lateral);
                    HunterCell cell = grid.cell(x, z);
                    allKnown &= cell != null && cell.era() != ChunkEra.UNSEEN;
                }
            }
            route.searchAllObserved = allKnown;
            if (allKnown) return Success.INSTANCE;
            int[] lateral = {0, -vd, vd, -vd, vd};
            int forward = route.searchIndex < 3 ? vd : 2 * vd;
            long target = HunterCell.key((int) Math.round(HunterCell.x(base) + Math.cos(route.heading) * forward - Math.sin(route.heading) * lateral[route.searchIndex]),
                (int) Math.round(HunterCell.z(base) + Math.sin(route.heading) * forward + Math.cos(route.heading) * lateral[route.searchIndex]));
            route.aim(target, ctx);
            if (route.distance(target) <= 2) route.searchIndex++;
            return new Running("bounded lateral scan " + route.searchIndex + "/5, up to two measured view distances");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
