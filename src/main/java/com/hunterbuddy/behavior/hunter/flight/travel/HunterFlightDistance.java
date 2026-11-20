package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public final class HunterFlightDistance {
    private HunterDimension dimension;
    private double x;
    private double z;
    private double total;
    private double previousCommand;

    public void observe(HunterDimension current, double nextX, double nextZ) {
        double delta = Math.hypot(nextX - x, nextZ - z);
        if (current == HunterDimension.NETHER && dimension == current && delta < 64) total += delta;
        dimension = current; x = nextX; z = nextZ;
    }

    public double command() {
        double travelled = total - previousCommand;
        previousCommand = total;
        return travelled;
    }
}
