package com.hunterbuddy.modules.highwaynav.network;

public record Highway(String name, HighwayType type, boolean isHorizontal, double constCoord, double minCoord, double maxCoord) {
    public boolean isDiagonal() {
        return type == HighwayType.DIAGONAL || type == HighwayType.DIAMOND;
    }

    public boolean contains(double x, double z, double tolerance) {
        return switch (type) {
            case CARDINAL, RING_ROAD, GRID -> isHorizontal
                ? Math.abs(z - constCoord) <= tolerance && x >= minCoord - tolerance && x <= maxCoord + tolerance
                : Math.abs(x - constCoord) <= tolerance && z >= minCoord - tolerance && z <= maxCoord + tolerance;
            case DIAGONAL -> Math.abs((isHorizontal ? x + z : x - z) - constCoord) <= tolerance;
            case DIAMOND -> Math.abs((isHorizontal ? x + z : x - z) - constCoord) <= tolerance
                && x >= minCoord - tolerance && x <= maxCoord + tolerance;
        };
    }

    public double clampRunning(double coordinate) {
        return Math.max(minCoord, Math.min(maxCoord, coordinate));
    }
}
