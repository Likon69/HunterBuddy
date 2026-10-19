package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterRecover extends Node {
    private final HunterRoute route;

    public HunterRecover(HunterRoute route) { super("hunter-return-to-last-known-segment-point"); this.route = route; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (route.lastKnown == null) { route.endBranch("no last known trail point", false); return Success.INSTANCE; }
        route.aim(route.lastKnown, ctx);
        if (route.phase != HunterRoute.Phase.RECOVER) return Success.INSTANCE;
        if (route.distance(route.lastKnown) > 2) return new Running("returning to last known old band");
        HunterGrid grid = route.runtime.regions().grid();
        if (grid == null || !route.navigation.oldInView(grid, route.x(), route.z(), route.vd())) route.endBranch("old trail absent at recovery point", false);
        else {
            route.noOldSince = -1;
            route.gap = 0;
            route.phase = HunterRoute.Phase.FOLLOW;
        }
        return Success.INSTANCE;
    }
}
