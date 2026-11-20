package com.hunterbuddy.behavior.hunter.trail.following;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;

public final class HunterPredictionAdvance {
    public static final int MAX_BLOCKS = 4 * 16;
    private HunterViewEnd tip;
    private HunterGroundPoint origin;
    private double travelled;

    void begin(HunterViewEnd end, HunterGroundPoint start) {
        tip = end;
        origin = start;
        travelled = 0;
    }

    void reset() { tip = null; origin = null; travelled = 0; }

    boolean exhausted(Sensors sensors) {
        if (tip == null) return false;
        double progress = (sensors.x() - origin.x()) * Math.cos(tip.direction())
            + (sensors.z() - origin.z()) * Math.sin(tip.direction());
        travelled = Math.max(travelled, progress);
        return travelled >= MAX_BLOCKS;
    }
}
