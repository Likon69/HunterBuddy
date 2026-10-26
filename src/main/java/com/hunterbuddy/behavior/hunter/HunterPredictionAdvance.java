package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;

final class HunterPredictionAdvance {
    static final int MAX_BLOCKS = 4 * 16;
    private HunterViewEnd tip;
    private HunterGroundPoint previous;
    private double previousProjection;
    private double travelled;

    void observe(HunterViewEnd end, Sensors sensors) {
        update(sensors);
        if (end == null || tip != null && tip.cap() == end.cap()) return;
        tip = end;
        previous = new HunterGroundPoint(sensors.x(), sensors.z());
        previousProjection = projection(previous);
        travelled = Math.max(0, previousProjection);
    }

    boolean exhausted(Sensors sensors) { update(sensors); return travelled >= MAX_BLOCKS; }

    private void update(Sensors sensors) {
        if (tip == null) return;
        HunterGroundPoint current = new HunterGroundPoint(sensors.x(), sensors.z());
        double projection = projection(current);
        if (previous != null) {
            double leg = previous.distanceTo(current);
            if (previousProjection >= 0) travelled += leg;
            else if (projection > 0) travelled += leg * projection / (projection - previousProjection);
        }
        previous = current;
        previousProjection = projection;
    }

    private double projection(HunterGroundPoint point) {
        return (point.x() - HunterCell.x(tip.cap()) * 16 - 8) * Math.cos(tip.direction())
            + (point.z() - HunterCell.z(tip.cap()) * 16 - 8) * Math.sin(tip.direction());
    }
}
