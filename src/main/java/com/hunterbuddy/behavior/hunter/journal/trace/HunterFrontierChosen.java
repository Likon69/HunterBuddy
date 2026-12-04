package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;

public final class HunterFrontierChosen {
    private static final int RANKED_SHOWN = 4;

    private HunterFrontierChosen() {}

    public static void note(HunterRoute route, int attempt) {
        HunterFrontier next = route.choice().next();
        HunterGrid grid = route.runtime().regions().grid();
        route.runtime().log("FRONTIER_CHOSEN id=" + next.id() + " source=" + route.choice().ranking().source() + " target=" + HunterCell.x(next.target()) + "," + HunterCell.z(next.target())
            + " priority=" + next.priority() + " travelCost=" + (1 + route.navigation().travelDistance(grid, route.player().x() / 16, route.player().z() / 16, next.target()))
            + " attempt=" + attempt + " ranked=[" + route.choice().ranking().top(RANKED_SHOWN) + "]");
    }
}
