package com.hunterbuddy.behavior.hunter;

public record HunterSupplyNeed(HunterSupplyKind kind, int have, int minimum, int target) {
    boolean unmet() { return have < minimum; }
    int shortfall() { return Math.max(0, minimum - have); }
    int missing() { return Math.max(0, target - have); }
}
