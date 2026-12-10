package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;

final class HunterStallClock {
    static final long STALL_TICKS = 200;
    private static final long NO_CELL = Long.MIN_VALUE;

    private long cell = NO_CELL;
    private long since;
    private boolean noted;
    private long best = Long.MAX_VALUE;
    private long bestSince;

    boolean stalled(long here, int radius, long now) {
        if (cell == NO_CELL || HunterFrontPath.cellsApart(here, cell) > radius) {
            cell = here;
            since = now;
            noted = false;
        }
        return now - since >= STALL_TICKS;
    }

    boolean noProgress(long distance, long now) {
        if (distance < best) {
            best = distance;
            bestSince = now;
        }
        return now - bestSince >= STALL_TICKS;
    }

    long best() { return best; }

    long idle(long now) { return now - bestSince; }

    long ticks(long now) { return now - since; }

    boolean firstNote() {
        boolean first = !noted;
        noted = true;
        return first;
    }

    void reset() {
        cell = NO_CELL;
        best = Long.MAX_VALUE;
    }
}
