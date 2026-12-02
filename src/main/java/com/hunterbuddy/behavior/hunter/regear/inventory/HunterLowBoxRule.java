package com.hunterbuddy.behavior.hunter.regear.inventory;

public final class HunterLowBoxRule {
    private HunterLowBoxRule() {}

    public static boolean covers(int obsidian, int boxCost, int enderChests, int enderChestFloor, int target) {
        int convertible = Math.max(0, enderChests - enderChestFloor - 1);
        return obsidian - boxCost + convertible * HunterRegearNeeds.OBSIDIAN_PER_ENDER_CHEST >= target;
    }
}
