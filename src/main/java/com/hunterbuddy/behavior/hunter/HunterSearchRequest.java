package com.hunterbuddy.behavior.hunter;

public record HunterSearchRequest(HunterDimension dimension, long tick, Reason reason) {
    public enum Reason { EXHAUSTED, NO_TRAIL_AT_START, DATA_UNAVAILABLE, USER_LINE }

    boolean valid() { return dimension != null && reason != null; }
}
