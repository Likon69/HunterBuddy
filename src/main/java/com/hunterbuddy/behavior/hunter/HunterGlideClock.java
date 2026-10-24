package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;

final class HunterGlideClock {
    private final int limit;
    private int ticks;

    HunterGlideClock(int limit) { this.limit = limit; }

    void restart() { ticks = 0; }

    int ticks() { return ticks; }

    boolean exceeded(Sensors sensors) {
        ticks = sensors.gliding() ? ticks + 1 : 0;
        return ticks > limit;
    }
}
