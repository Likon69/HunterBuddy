package com.hunterbuddy.behavior.core.runtime;

import com.hunterbuddy.behavior.core.result.Failure;

public record UtilityFailure(int consecutive, long retryAtMs, Failure cause) {
    public static final UtilityFailure NONE = new UtilityFailure(0, 0, null);

    public boolean abandoned() {
        return consecutive >= 3;
    }

    public boolean waiting(long nowMs) {
        return !abandoned() && nowMs < retryAtMs;
    }
}
