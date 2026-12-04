package com.hunterbuddy.behavior.hunter.regear.inventory;

public final class HunterElytraFloor {
    private HunterElytraFloor() {}

    public static int minimum(int minimumSetting, int goal) {
        return Math.min(minimumSetting, goal);
    }

    public static boolean exhausted(int usable, int minimumSetting, int goal) {
        return usable < minimum(minimumSetting, goal);
    }
}
