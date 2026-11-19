package com.hunterbuddy.behavior.hunter;

final class HunterReturnPlacement {
    enum Way { IN_PLACE, ARRIVAL_PORTAL }

    private HunterReturnPlacement() {}

    static Way choose(HunterDimension player, HunterCrossing crossing, double chunksToArrivalPortal, int returnArrivalChunks, boolean deepNetherHere) {
        boolean overworldToNether = player == HunterDimension.OVERWORLD && crossing.from() == HunterDimension.NETHER && crossing.to() == HunterDimension.OVERWORLD;
        boolean untried = crossing.returnAttempts() == 0;
        boolean longer = chunksToArrivalPortal > returnArrivalChunks;
        return overworldToNether && untried && longer && !deepNetherHere ? Way.IN_PLACE : Way.ARRIVAL_PORTAL;
    }
}
