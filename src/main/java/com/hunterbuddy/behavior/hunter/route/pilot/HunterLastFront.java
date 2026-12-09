package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;

final class HunterLastFront {
    private static final long NO_FRONT = Long.MIN_VALUE;

    private static final long NOT_CLOSED = Long.MIN_VALUE;

    private long lastFront = NO_FRONT;
    private long closedSince = NOT_CLOSED;

    void note(long front) { lastFront = front; }

    void noteSearch(boolean closed, long tick) {
        if (!closed) closedSince = NOT_CLOSED;
        else if (closedSince == NOT_CLOSED) closedSince = tick;
    }

    boolean closedFor(long tick, int ticks) { return closedSince != NOT_CLOSED && tick - closedSince >= ticks; }

    boolean closedSeen() { return closedSince != NOT_CLOSED; }

    boolean same(long front) {
        return lastFront != NO_FRONT && HunterFrontPath.cellsApart(front, lastFront) <= HunterFrontPath.SAME_FRONT_CELLS;
    }
}
