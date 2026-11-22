package com.hunterbuddy.behavior.hunter.crossing.portals;

enum HunterPortalApproachStep {
    LAND("land"), SET_DOWN("land"), WALK("walk"), WALK_BREAK("walk-break");

    private final String label;

    HunterPortalApproachStep(String label) { this.label = label; }

    String label() { return label; }
}
