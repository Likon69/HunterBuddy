package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;

public enum HunterTrailKind {
    BOTH, OLD_ONLY, MODERN_ONLY;

    public boolean admits(ChunkEra era) {
        return switch (era) {
            case OLD_112 -> this != MODERN_ONLY;
            case MODERN_STORED -> this != OLD_ONLY;
            default -> true;
        };
    }
}
