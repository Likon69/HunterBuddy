package com.hunterbuddy.behavior.hunter.trail.following;

public record HunterViewInput(double x, double z, double heading, int radius) {
    public boolean valid() { return Double.isFinite(x) && Double.isFinite(z) && Double.isFinite(heading) && radius >= 0; }
}
