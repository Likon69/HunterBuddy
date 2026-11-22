package com.hunterbuddy.behavior.hunter.flight.travel;

import net.minecraft.util.math.BlockPos;

final class HunterNativeRelaunch {
    static final int MAX_RELAUNCHES = 3;
    private boolean enabled;
    private boolean flown;
    private boolean pending;
    private BlockPos goal;
    private int attempts;

    void enable() { enabled = true; }
    void noteAirborne() { flown = true; }

    void judge(boolean landedAway, BlockPos destination) {
        pending = enabled && flown && landedAway && destination != null && (!destination.equals(goal) || attempts < MAX_RELAUNCHES);
    }

    int begin(BlockPos destination) {
        if (!destination.equals(goal)) {
            goal = destination.toImmutable();
            attempts = 0;
        }
        pending = false;
        flown = false;
        return ++attempts;
    }

    void reset() {
        goal = null;
        attempts = 0;
        pending = false;
        flown = false;
    }

    boolean pending() { return pending; }
}
