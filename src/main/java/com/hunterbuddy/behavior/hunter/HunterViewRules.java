package com.hunterbuddy.behavior.hunter;

public record HunterViewRules(boolean strict, boolean around, double previousChoice, int corridor, int visitedChunks) {
    public HunterViewRules {
        if (corridor < 0 || visitedChunks < 0) throw new IllegalArgumentException("Invalid hunter view rules");
    }
}
