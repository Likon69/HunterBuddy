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
    private long stalledGoal = NONE;

    HunterFrontStall(HunterRouteRuntime runtime) { this.runtime = runtime; }

    boolean skipped(long cell) { return skipped.contains(cell); }

    void idle() {
        anchor = NONE;
        clock.reset();
    }

    void watch(String branchKey, long goal, long here, int midView, int viewRadius, long now) {
        if (!branchKey.equals(branch)) {
            branch = branchKey;
            forget();
        }
        if (stalledGoal != NONE && HunterFrontPath.cellsApart(here, stalledGoal) > viewRadius) forget();
        if (anchor == NONE || HunterFrontPath.cellsApart(goal, anchor) > midView) {
            anchor = goal;
            clock.reset();
        }
        long distance = HunterFrontPath.cellsApart(here, goal);
        if (clock.noProgress(distance, now)) skip(goal, midView, distance, now);
    }

    private void skip(long goal, int midView, long distance, long now) {
        for (int dx = -midView; dx <= midView; dx++) for (int dz = -midView; dz <= midView; dz++) skipped.add(HunterCell.key(HunterCell.x(goal) + dx, HunterCell.z(goal) + dz));
        stalledGoal = goal;
        runtime.log("FRONT_STALLED_SKIPPED cell=" + HunterCell.x(goal) + "," + HunterCell.z(goal) + " ticks=" + clock.idle(now) + " distance=" + distance + " skipped=" + skipped.size());
        idle();
    }

    private void forget() {
        skipped.clear();
        stalledGoal = NONE;
        idle();
    }
}
