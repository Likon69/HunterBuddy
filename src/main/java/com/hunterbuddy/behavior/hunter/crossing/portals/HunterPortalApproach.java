package com.hunterbuddy.behavior.hunter.crossing.portals;

final class HunterPortalApproach {
    private static final int LAND_PASSES = 1;
    private static final int WALK_TRIES = 2;
    private static final int BREAK_TRIES = 2;

    private int attempt;
    private int landPasses;
    private int walkTries;
    private HunterPortalApproachStep step = HunterPortalApproachStep.LAND;
    private String reason = "start";
    private String outcome = "start";

    HunterPortalApproachStep choose(boolean airborne) {
        attempt++;
        if (airborne) {
            walkTries = 0;
            step = landPasses++ < LAND_PASSES ? HunterPortalApproachStep.LAND : HunterPortalApproachStep.SET_DOWN;
        } else {
            landPasses = 0;
            if (walkTries >= WALK_TRIES + BREAK_TRIES) walkTries = 0;
            step = walkTries++ < WALK_TRIES ? HunterPortalApproachStep.WALK : HunterPortalApproachStep.WALK_BREAK;
        }
        reason = outcome;
        return step;
    }

    void succeeded() {
        outcome = step.label() + "-done";
    }

    void failed(String why) {
        outcome = step.label() + "-failed:" + why;
    }

    HunterPortalApproachStep step() { return step; }

    int attempt() { return attempt; }

    String reason() { return reason; }
}
