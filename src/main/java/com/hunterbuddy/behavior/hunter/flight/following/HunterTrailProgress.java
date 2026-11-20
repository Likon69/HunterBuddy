package com.hunterbuddy.behavior.hunter.flight.following;

public record HunterTrailProgress(Double startX, Double startZ, double maximum, double proven, Long gainAge, Long observedAge) {
    public boolean valid() {
        return (startX == null) == (startZ == null) && finiteOrNull(startX) && finiteOrNull(startZ)
            && Double.isFinite(maximum) && maximum >= 0 && Double.isFinite(proven) && proven >= 0
            && (gainAge == null || gainAge >= 0) && (observedAge == null || observedAge >= 0);
    }

    private static boolean finiteOrNull(Double value) { return value == null || Double.isFinite(value); }
}
