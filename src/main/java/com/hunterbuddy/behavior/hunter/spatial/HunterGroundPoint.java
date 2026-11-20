package com.hunterbuddy.behavior.hunter.spatial;

public record HunterGroundPoint(double x, double z) {
    public double distanceTo(HunterGroundPoint other) { return Math.hypot(other.x - x, other.z - z); }
}
