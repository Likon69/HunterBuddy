package com.hunterbuddy.behavior.hunter;

import java.util.List;
import java.util.function.Consumer;

final class HunterCrossingState {
    private static final long NONE = Long.MIN_VALUE;
    private final HunterSettings settings;
    private final Consumer<String> log;
    private boolean stable;
    private long contraryFrom = NONE;

    HunterCrossingState(HunterSettings settings, Consumer<String> log) {
        this.settings = settings;
        this.log = log;
    }

    boolean stable() { return stable; }

    void reset() {
        stable = false;
        contraryFrom = NONE;
    }

    void observe(List<HunterTrailBranch> branches, long tick) {
        boolean seen = separated(branches) >= 2;
        if (seen == stable) {
            contraryFrom = NONE;
            return;
        }
        if (contraryFrom == NONE) contraryFrom = tick;
        if (tick - contraryFrom < settings.integer("crossing-hold-ticks")) return;
        stable = seen;
        contraryFrom = NONE;
        log.accept("CROSSING_STATE crossing=" + stable);
    }

    private int separated(List<HunterTrailBranch> branches) {
        double minimum = Math.toRadians(settings.decimal("crossing-min-angle"));
        int count = 0;
        for (HunterTrailBranch branch : branches) {
            boolean apart = branches.stream().anyMatch(other -> other != branch
                && Math.abs(Math.IEEEremainder(other.heading() - branch.heading(), 2 * Math.PI)) >= minimum);
            if (apart) count++;
        }
        return count;
    }
}
