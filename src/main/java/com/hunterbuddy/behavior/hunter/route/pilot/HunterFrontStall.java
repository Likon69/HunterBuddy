package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

final class HunterFrontStall {
    private static final long NONE = Long.MIN_VALUE;

    private final HunterRouteRuntime runtime;
    private final HunterStallClock clock = new HunterStallClock();
    private final LongOpenHashSet skipped = new LongOpenHashSet();
    private String branch = "";
    private long anchor = NONE;
    private long stalledAt = NONE;

    HunterFrontStall(HunterRouteRuntime runtime) { this.runtime = runtime; }

    boolean skipped(long cell) { return skipped.contains(cell); }

    void idle() {
        anchor = NONE;
        clock.reset();
    }

    void leave(long here, int viewRadius) {
        if (stalledAt != NONE && HunterFrontPath.cellsApart(here, stalledAt) > viewRadius) forget();
    }

    void watch(String branchKey, long goal, long here, int midView, long now) {
        if (!branchKey.equals(branch)) {
            branch = branchKey;
            forget();
        }
        if (anchor == NONE || HunterFrontPath.cellsApart(goal, anchor) > midView) {
            anchor = goal;
            clock.reset();
        }
        long distance = HunterFrontPath.cellsApart(here, goal);
        if (clock.noProgress(distance, now)) skip(goal, here, midView, distance, now);
    }

    private void skip(long goal, long here, int midView, long distance, long now) {
        for (int dx = -midView; dx <= midView; dx++) for (int dz = -midView; dz <= midView; dz++) skipped.add(HunterCell.key(HunterCell.x(goal) + dx, HunterCell.z(goal) + dz));
        stalledAt = here;
        runtime.log("FRONT_STALLED_SKIPPED cell=" + HunterCell.x(goal) + "," + HunterCell.z(goal) + " ticks=" + clock.idle(now) + " distance=" + distance + " skipped=" + skipped.size());
        idle();
    }

    void forget() {
        skipped.clear();
        stalledAt = NONE;
        idle();
    }
}
