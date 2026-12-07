package com.hunterbuddy.modules.highwaynav.network;

final class HighwayShapes {
    private static final double INFINITE = Double.MAX_VALUE;
    private static final double GRID_LIMIT = 50000.5;

    private HighwayShapes() {}

    static Highway axisAlongX() {
        return new Highway("+X/-X axis (Z=0)", HighwayType.CARDINAL, true, 0, -INFINITE, INFINITE);
    }

    static Highway axisAlongZ() {
        return new Highway("+Z/-Z axis (X=0)", HighwayType.CARDINAL, false, 0, -INFINITE, INFINITE);
    }

    static Highway diagonalPositive() {
        return new Highway("diagonal (X=Z)", HighwayType.DIAGONAL, false, 0, -INFINITE, INFINITE);
    }

    static Highway diagonalNegative() {
        return new Highway("diagonal (X=-Z)", HighwayType.DIAGONAL, true, 0, -INFINITE, INFINITE);
    }

    static Highway ringHorizontal(double coordinate) {
        double limit = Math.abs(coordinate);
        return new Highway(String.format("ring road Z=%.0f", coordinate), HighwayType.RING_ROAD, true, coordinate, -limit, limit);
    }

    static Highway ringVertical(double coordinate) {
        double limit = Math.abs(coordinate);
        return new Highway(String.format("ring road X=%.0f", coordinate), HighwayType.RING_ROAD, false, coordinate, -limit, limit);
    }

    static Highway diamond(boolean sum, double constant) {
        String name = String.format(sum ? "diamond X+Z=%.0f" : "diamond X-Z=%.0f", constant);
        return new Highway(name, HighwayType.DIAMOND, sum, constant, Math.min(0, constant), Math.max(0, constant));
    }

    static Highway gridHorizontal(double coordinate) {
        return new Highway(String.format("grid Z=%.1f", coordinate), HighwayType.GRID, true, coordinate, -GRID_LIMIT, GRID_LIMIT);
    }

    static Highway gridVertical(double coordinate) {
        return new Highway(String.format("grid X=%.1f", coordinate), HighwayType.GRID, false, coordinate, -GRID_LIMIT, GRID_LIMIT);
    }
}
