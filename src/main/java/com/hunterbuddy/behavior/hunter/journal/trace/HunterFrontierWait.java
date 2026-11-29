package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchLedger;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;

public final class HunterFrontierWait {
    private HunterFrontierWait() {}

    public static void note(HunterRoute route) {
        HunterGrid grid = route.runtime().regions().grid();
        HunterDimension dimension = route.session().dimension();
        var ledger = route.choice().ledger();
        StringBuilder frontiers = new StringBuilder();
        int total = 0, ended = 0, parked = 0;
        if (grid != null) for (HunterFrontier frontier : grid.frontier().values()) {
            total++;
            if (ledger.ended(dimension, frontier.id())) ended++;
            if (ledger.parked(frontier.id())) parked++;
            if (total <= 5) frontiers.append(frontier.id()).append('@').append(Math.round(route.navigation().distance(frontier.target()))).append(' ');
        }
        route.runtime().log("FRONTIER_WAIT dimension=" + dimension + " grid=" + (grid != null) + " frontiers=" + total + " ended=" + ended + " parked=" + parked
            + " parkedForCrossing=" + ledger.parkedFor(dimension, HunterBranchLedger.CROSSING_NOW).size() + " skipSelected=" + route.crossingRun().skipSelected()
            + " first=" + frontiers.toString().trim());
    }
}
