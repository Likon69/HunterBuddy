package com.hunterbuddy.behavior.hunter.flight.travel;

final class HunterStepOutDue {
    private HunterStepOutDue() {}

    static boolean leavingTheFrame(boolean gateDue, boolean swimming, boolean onLaunchCell) {
        return gateDue && !swimming && !onLaunchCell;
    }

    static boolean due(boolean leavingTheFrame, boolean centringOffTheFrame) { return leavingTheFrame || centringOffTheFrame; }

    static boolean grounded(boolean onGround, boolean gliding, boolean inWater, boolean submerged) {
        return onGround && !gliding && !inWater && !submerged;
    }

    static boolean centringOffTheFrame(boolean grounded, boolean onLaunchCell, boolean offCentre, boolean attempted) {
        return grounded && onLaunchCell && offCentre && !attempted;
    }
}
