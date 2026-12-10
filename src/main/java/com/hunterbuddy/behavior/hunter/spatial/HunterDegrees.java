package com.hunterbuddy.behavior.hunter.spatial;

public final class HunterDegrees {
    private HunterDegrees() {}

    public static long of(double radians) { return Math.floorMod(Math.round(Math.toDegrees(radians)), 360L); }
}
