package com.hunterbuddy.behavior.hunter.route.branches;

public record HunterMissionMark(double heading, long cell, int yaw) {
    public static int yawOf(double degrees) { return (int) Math.floorMod(Math.round(degrees), 360L); }
}
