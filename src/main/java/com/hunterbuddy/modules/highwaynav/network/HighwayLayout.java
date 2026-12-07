package com.hunterbuddy.modules.highwaynav.network;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class HighwayLayout {
    private static final double[] RING_DISTANCES = {200, 500, 750, 1000, 1500, 2000, 2500, 3131, 3500, 5000, 6250, 7500, 10000, 12500,
        15000, 20000, 25000, 50000, 55000, 62500, 75000, 100000, 125000, 250000, 500000, 750000, 1000000, 1250000, 1568852, 1875000,
        2500000, 3750000};
    private static final double[] DIAMOND_DISTANCES = {2500, 5000, 10000, 25000, 50000, 125000, 250000, 500000, 3750000};
    private static final int GRID_LINES = 10;
    private static final double GRID_SPACING = 5000;
    private static final double GRID_OFFSET = 0.5;

    private HighwayLayout() {}

    static List<Highway> build() {
        List<Highway> highways = new ArrayList<>();
        highways.add(HighwayShapes.axisAlongX());
        highways.add(HighwayShapes.axisAlongZ());
        highways.add(HighwayShapes.diagonalPositive());
        highways.add(HighwayShapes.diagonalNegative());
        for (double distance : RING_DISTANCES) {
            highways.add(HighwayShapes.ringHorizontal(distance));
            highways.add(HighwayShapes.ringHorizontal(-distance));
            highways.add(HighwayShapes.ringVertical(distance));
            highways.add(HighwayShapes.ringVertical(-distance));
        }
        for (double distance : DIAMOND_DISTANCES) {
            highways.add(HighwayShapes.diamond(true, distance));
            highways.add(HighwayShapes.diamond(true, -distance));
            highways.add(HighwayShapes.diamond(false, distance));
            highways.add(HighwayShapes.diamond(false, -distance));
        }
        for (int line = 1; line <= GRID_LINES; line++) {
            double coordinate = line * GRID_SPACING + GRID_OFFSET;
            highways.add(HighwayShapes.gridHorizontal(coordinate));
            highways.add(HighwayShapes.gridHorizontal(-coordinate));
            highways.add(HighwayShapes.gridVertical(coordinate));
            highways.add(HighwayShapes.gridVertical(-coordinate));
        }
        return Collections.unmodifiableList(highways);
    }
}
