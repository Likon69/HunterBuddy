package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public final class HunterAwayFromHighway {
    private static final int CANDIDATE_HEADINGS = 16;
    private final HunterHighways highways;

    public HunterAwayFromHighway(HunterHighways highways) { this.highways = highways; }

    public double heading(HunterDimension dimension, double x, double z, int probeBlocks) {
        double best = 0;
        double farthest = Double.NEGATIVE_INFINITY;
        for (int step = 0; step < CANDIDATE_HEADINGS; step++) {
            double heading = step * 2 * Math.PI / CANDIDATE_HEADINGS;
            double clearance = highways.distance(dimension, x + Math.cos(heading) * probeBlocks, z + Math.sin(heading) * probeBlocks);
            if (clearance > farthest) {
                farthest = clearance;
                best = heading;
            }
        }
        return best;
    }

    public double turned(double heading, int round, double turnRadians) {
        if (round == 0) return heading;
        return heading + (round % 2 == 1 ? turnRadians : -turnRadians);
    }
}
