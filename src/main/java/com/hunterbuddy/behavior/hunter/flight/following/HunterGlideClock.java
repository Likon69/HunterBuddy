package com.hunterbuddy.behavior.hunter.flight.following;

import com.hunterbuddy.behavior.core.runtime.Sensors;

public final class HunterGlideClock {
    private final int limit;
    private int ticks;

    public HunterGlideClock(int limit) { this.limit = limit; }

    void restart() { ticks = 0; }

    public int ticks() { return ticks; }

    public boolean exceeded(Sensors sensors) {
        ticks = sensors.gliding() ? ticks + 1 : 0;
        return ticks > limit;
    }
}
