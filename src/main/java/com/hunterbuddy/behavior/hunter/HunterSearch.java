package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterSearch extends Node {
    private final HunterRoute route;

    public HunterSearch(HunterRoute route) { super("hunter-bounded-lateral-continuation-search"); this.route = route; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        HunterGrid grid = route.runtime.regions().grid();
        if (grid == null) { route.endBranch("continuation memory unavailable", false); return Success.INSTANCE; }
        int vd = route.vd();
        int tolerance = (int) Math.ceil(Math.max(route.tuning().minGap(),
            route.tuning().gapMultiplier() * (route.segment == null ? 0 : route.segment.gapMedian())));
        long base = route.navigation.ahead(route.gapOrigin, route.heading, tolerance);
        boolean allKnown = true;
        for (int forward = 1; forward <= 2 * vd; forward++) {
            long probe = route.navigation.ahead(base, route.heading, forward);
            Long continuation = route.navigation.center(grid, route.dimension, HunterCell.x(probe), HunterCell.z(probe),
                route.heading, vd, route.tuning());
            if (continuation != null) {
                route.aim(continuation, ctx);
                if (route.distance(continuation) <= 2) {
                    route.lastKnown = continuation;
                    route.gap = 0;
                    route.phase = HunterRoute.Phase.FOLLOW;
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
        if (allKnown) {
            route.endBranch("no old continuation in fully observed bounded scan", true);
            return Success.INSTANCE;
        }
        if (route.searchIndex >= 5) {
            route.endBranch("bounded scan exhausted with unseen cells; endpoint unconfirmed", false);
            return Success.INSTANCE;
        }
        int[] lateral = {0, -vd, vd, -vd, vd};
        int forward = route.searchIndex < 3 ? vd : 2 * vd;
        long target = HunterCell.key((int) Math.round(HunterCell.x(base) + Math.cos(route.heading) * forward - Math.sin(route.heading) * lateral[route.searchIndex]),
            (int) Math.round(HunterCell.z(base) + Math.sin(route.heading) * forward + Math.cos(route.heading) * lateral[route.searchIndex]));
        route.aim(target, ctx);
        if (route.distance(target) <= 2) route.searchIndex++;
        return new Running("bounded lateral scan " + route.searchIndex + "/5, up to two measured view distances");
    }
}
