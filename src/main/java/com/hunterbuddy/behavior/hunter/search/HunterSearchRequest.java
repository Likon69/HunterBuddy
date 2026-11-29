package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public record HunterSearchRequest(HunterDimension dimension, long tick, Reason reason) {
    public enum Reason { EXHAUSTED, NO_TRAIL_AT_START, DATA_UNAVAILABLE, USER_LINE, CROSSING_ARRIVAL }

    boolean valid() { return dimension != null && reason != null; }
}
