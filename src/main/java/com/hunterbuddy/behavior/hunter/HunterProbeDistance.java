package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.TickContext;

final class HunterProbeDistance {
    private double distance;
    private double x;
    private double z;
    private long tick = -1;

    boolean started() { return tick >= 0; }
    double distance() { return distance; }

    HunterProbeState snapshot() { return new HunterProbeState(distance, x, z, tick); }

    void restore(HunterProbeState state, long shift) {
        distance = state.distance();
        x = state.x();
        z = state.z();
        tick = state.tick() < 0 ? -1 : Math.max(0, state.tick() + shift);
    }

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
