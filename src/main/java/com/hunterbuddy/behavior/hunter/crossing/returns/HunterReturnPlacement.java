package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

final class HunterReturnPlacement {
    enum Way { IN_PLACE, ARRIVAL_PORTAL }

    private HunterReturnPlacement() {}

    static Way choose(HunterDimension player, HunterCrossing crossing, double chunksToArrivalPortal, int returnArrivalChunks, boolean deepNetherHere) {
        boolean overworldToNether = player == HunterDimension.OVERWORLD && crossing.returnsToOverworldFromNether();
        boolean untried = crossing.returnAttempts() == 0;
        boolean longer = chunksToArrivalPortal > returnArrivalChunks;
        boolean original = untried && longer && !deepNetherHere;
        return overworldToNether && (original || crossing.returnsExhausted()) ? Way.IN_PLACE : Way.ARRIVAL_PORTAL;
    }
}
