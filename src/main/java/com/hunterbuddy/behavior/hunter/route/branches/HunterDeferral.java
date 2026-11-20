package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;

public record HunterDeferral(HunterDimension dimension, String reason, long age, int resumes, int failures, Long target, int cells, boolean woken,
    int unseenEnds, HunterFrontier unseenFrontier, Long unseenObservation) {
    public HunterDeferral {
        reason = reason == null ? "" : reason;
        if (dimension == null || age < 0 || resumes < 0 || failures < 0 || cells < 0 || unseenEnds < 0) throw new IllegalArgumentException("Invalid hunter branch deferral");
    }
}
