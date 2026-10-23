package com.hunterbuddy.behavior.hunter;

public record HunterProbeState(double distance, double x, double z, long tick) {
    public boolean valid() {
        return Double.isFinite(distance) && distance >= 0 && Double.isFinite(x) && Double.isFinite(z);
    }
}
