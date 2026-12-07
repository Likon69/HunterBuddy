package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public final class HunterFlightDistance {
    private HunterDimension dimension;
    private double x;
    private double z;

    public void observe(HunterDimension current, double nextX, double nextZ) {
        double delta = Math.hypot(nextX - x, nextZ - z);
        boolean flown = dimension == current && delta < 64;
        if (flown) HunterJournal.get().tally().distance(delta);
        dimension = current; x = nextX; z = nextZ;
    }
}
