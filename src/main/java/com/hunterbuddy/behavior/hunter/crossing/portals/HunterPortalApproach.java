package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterFindNativeLandingFloor;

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
    private int obsidianAtStart = -1;
    private boolean noDryFloor;
    private boolean dryFloorProven;
    private boolean startBudgetExceeded;

    static int cyclePasses() { return LAND_PASSES + 1 + WALK_TRIES + BREAK_TRIES; }

    void noteObsidian(int count) { if (obsidianAtStart < 0) obsidianAtStart = count; }

    int obsidianPlaced(int count) { return Math.max(0, obsidianAtStart - count); }


    boolean dryFloorProven() { return dryFloorProven; }

    boolean hopeless() { return noDryFloor && startBudgetExceeded; }

    String why() {
        return (noDryFloor ? "no-dry-floor" : "") + (noDryFloor && startBudgetExceeded ? "+" : "") + (startBudgetExceeded ? "walk-budget" : "")
            + (!noDryFloor && !startBudgetExceeded ? "approach-cycle-exhausted" : "");
    }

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
        if (step == HunterPortalApproachStep.LAND || step == HunterPortalApproachStep.SET_DOWN) dryFloorProven = true;
    }

    void failed(Failure failure) {
        if (failure != null && failure.reason().contains(HunterFindNativeLandingFloor.NO_FLOOR)) noDryFloor = true;
        if (failure != null && failure.code() == FailureCode.LOOP) startBudgetExceeded = true;
        outcome = step.label() + "-failed:" + (failure == null ? "unknown" : failure.code() + ":" + failure.reason());
    }

    HunterPortalApproachStep step() { return step; }

    int attempt() { return attempt; }

    String reason() { return reason; }
}
