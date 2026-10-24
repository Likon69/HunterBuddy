package com.hunterbuddy.behavior.hunter;

record HunterGroundPoint(double x, double z) {
    double distanceTo(HunterGroundPoint other) { return Math.hypot(other.x - x, other.z - z); }
}
