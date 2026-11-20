package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;

public record HunterCrossing(String id, HunterDimension from, HunterDimension to,
                             HunterCheckPoint source, HunterCheckPoint destination, String candidate,
                             List<HunterCheckPoint> placed, int returnAttempts) {
    public HunterCrossing {
        candidate = candidate == null ? "" : candidate;
        placed = placed == null ? List.of() : List.copyOf(placed);
    }

    public HunterCrossing failedReturn() {
        return new HunterCrossing(id, from, to, source, destination, candidate, placed, returnAttempts + 1);
    }
}
