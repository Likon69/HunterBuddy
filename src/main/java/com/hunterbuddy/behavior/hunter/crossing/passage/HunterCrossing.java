package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;

public record HunterCrossing(String id, HunterDimension from, HunterDimension to,
                             HunterCheckPoint source, HunterCheckPoint destination, String candidate,
                             List<HunterCheckPoint> placed, int returnAttempts, HunterCrossingOrigin origin) {
    public static final String LINE_RETURN_PREFIX = "line-return:";
    private static final int MAX_RETURN_ATTEMPTS = 3;

    public HunterCrossing {
        candidate = candidate == null ? "" : candidate;
        placed = placed == null ? List.of() : List.copyOf(placed);
    }

    public HunterCrossing(String id, HunterDimension from, HunterDimension to, HunterCheckPoint source, HunterCheckPoint destination, String candidate,
                          List<HunterCheckPoint> placed, int returnAttempts) {
        this(id, from, to, source, destination, candidate, placed, returnAttempts, HunterCrossingOrigin.HUNT);
    }

    public HunterCrossingOrigin origin() { return origin == null ? HunterCrossingOrigin.HUNT : origin; }

    public boolean synthetic() { return id.startsWith(LINE_RETURN_PREFIX); }

    public boolean returnsExhausted() { return returnAttempts >= MAX_RETURN_ATTEMPTS; }

    public boolean returnsToOverworldFromNether() { return from == HunterDimension.NETHER && to == HunterDimension.OVERWORLD; }

    public boolean droppedAfterFailedReturn() { return returnsExhausted() && !returnsToOverworldFromNether(); }

    public HunterCrossing failedReturn() {
        return new HunterCrossing(id, from, to, source, destination, candidate, placed, returnAttempts + 1, origin());
    }
}
