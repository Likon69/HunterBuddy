package com.hunterbuddy.modules.highwaynav.drive;

final class StuckWatch {
    private static final double MIN_GAIN = 2.0;
    private double bestDistance = Double.NaN;
    private int idleTicks;

    void reset() {
        bestDistance = Double.NaN;
        idleTicks = 0;
    }

    int observe(double distance) {
        if (Double.isNaN(bestDistance) || bestDistance - distance >= MIN_GAIN) {
            bestDistance = distance;
            idleTicks = 0;
        } else {
            idleTicks++;
        }
        return idleTicks;
    }
}
