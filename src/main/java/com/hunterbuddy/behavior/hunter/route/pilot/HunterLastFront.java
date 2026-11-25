package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;

final class HunterLastFront {
    private static final long NO_FRONT = Long.MIN_VALUE;

    private long lastFront = NO_FRONT;

    void note(long front) { lastFront = front; }

    boolean same(long front) {
        return lastFront != NO_FRONT && HunterFrontPath.cellsApart(front, lastFront) <= HunterFrontPath.SAME_FRONT_CELLS;
    }
}
