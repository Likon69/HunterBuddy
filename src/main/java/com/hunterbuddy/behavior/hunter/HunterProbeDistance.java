package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.TickContext;

final class HunterProbeDistance {
    private double distance;
    private double x;
    private double z;
    private long tick = -1;

    boolean started() { return tick >= 0; }
    double distance() { return distance; }

    void observe(TickContext ctx) {
        double nextX = ctx.sensors().x();
        double nextZ = ctx.sensors().z();
        if (tick >= 0 && ctx.tick() - tick == 1) distance += Math.hypot(nextX - x, nextZ - z);
        x = nextX;
        z = nextZ;
        tick = ctx.tick();
    }

    void reset() {
        distance = 0;
        tick = -1;
    }
}
