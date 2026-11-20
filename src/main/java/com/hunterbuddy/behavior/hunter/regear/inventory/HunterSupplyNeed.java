package com.hunterbuddy.behavior.hunter.regear.inventory;

public record HunterSupplyNeed(HunterSupplyKind kind, int have, int minimum, int target) {
    public boolean unmet() { return have < minimum; }
    int missing() { return Math.max(0, target - have); }
}
