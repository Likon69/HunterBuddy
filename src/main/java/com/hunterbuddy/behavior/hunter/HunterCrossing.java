package com.hunterbuddy.behavior.hunter;

import java.util.List;

public record HunterCrossing(String id, HunterDimension from, HunterDimension to,
                             HunterCheckPoint source, HunterCheckPoint destination, String candidate,
                             List<HunterCheckPoint> placed, int returnAttempts) {
    public HunterCrossing {
        candidate = candidate == null ? "" : candidate;
        placed = placed == null ? List.of() : List.copyOf(placed);
    }

    HunterCrossing failedReturn() {
        return new HunterCrossing(id, from, to, source, destination, candidate, placed, returnAttempts + 1);
    }
}
