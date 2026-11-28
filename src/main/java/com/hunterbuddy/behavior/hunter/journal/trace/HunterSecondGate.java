package com.hunterbuddy.behavior.hunter.journal.trace;

import java.util.function.LongSupplier;

public final class HunterSecondGate {
    private static final long TICKS = 20;
    private final LongSupplier clock;
    private long lastAt = Long.MIN_VALUE;

    public HunterSecondGate(LongSupplier clock) { this.clock = clock; }

    public boolean open() {
        long now = clock.getAsLong();
        if (lastAt != Long.MIN_VALUE && now - lastAt < TICKS) return false;
        lastAt = now;
        return true;
    }
}
