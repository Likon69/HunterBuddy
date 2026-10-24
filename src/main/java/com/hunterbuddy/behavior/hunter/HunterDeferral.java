package com.hunterbuddy.behavior.hunter;

public record HunterDeferral(HunterDimension dimension, String reason, long age, int resumes, Long target, int cells, boolean woken) {
    public HunterDeferral {
        reason = reason == null ? "" : reason;
        if (dimension == null || age < 0 || resumes < 0 || cells < 0) throw new IllegalArgumentException("Invalid hunter branch deferral");
    }
}
