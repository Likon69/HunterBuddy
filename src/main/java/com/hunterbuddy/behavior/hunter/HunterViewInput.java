package com.hunterbuddy.behavior.hunter;

public record HunterViewInput(double x, double z, double heading, int radius, boolean arrival, boolean strict, boolean around,
                              Double previousChoice) {
    HunterViewInput withoutChoice() { return new HunterViewInput(x, z, heading, radius, arrival, strict, around, null); }

    public boolean valid() {
        return Double.isFinite(x) && Double.isFinite(z) && Double.isFinite(heading) && radius >= 0
            && (previousChoice == null || Double.isFinite(previousChoice));
    }
}
