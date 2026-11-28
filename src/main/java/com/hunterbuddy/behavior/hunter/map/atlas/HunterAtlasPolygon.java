package com.hunterbuddy.behavior.hunter.map.atlas;

final class HunterAtlasPolygon {
    private static final int CAPACITY = 12;
    private double[] xs = new double[CAPACITY], ys = new double[CAPACITY];
    private double[] spareX = new double[CAPACITY], spareY = new double[CAPACITY];
    private int size;

    void clear() { size = 0; }
    void add(double x, double y) { xs[size] = x; ys[size++] = y; }
    int size() { return size; }
    double x(int index) { return xs[index]; }
    double y(int index) { return ys[index]; }

    void clip(HunterAtlasData.Bounds bounds) {
        for (int side = 0; side < 4 && size > 0; side++) clipSide(bounds, side);
    }

    private void clipSide(HunterAtlasData.Bounds bounds, int side) {
        int count = 0, previous = size - 1;
        double before = edge(bounds, side, previous);
        for (int at = 0; at < size; at++) {
            double after = edge(bounds, side, at);
            if ((before >= 0) != (after >= 0)) {
                double fraction = before / (before - after);
                spareX[count] = xs[previous] + (xs[at] - xs[previous]) * fraction;
                spareY[count++] = ys[previous] + (ys[at] - ys[previous]) * fraction;
            }
            if (after >= 0) { spareX[count] = xs[at]; spareY[count++] = ys[at]; }
            previous = at;
            before = after;
        }
        double[] oldX = xs, oldY = ys;
        xs = spareX; ys = spareY; spareX = oldX; spareY = oldY;
        size = count;
    }

    private double edge(HunterAtlasData.Bounds bounds, int side, int at) {
        return switch (side) {
            case 0 -> xs[at] - bounds.minX();
            case 1 -> bounds.maxX() - xs[at];
            case 2 -> ys[at] - bounds.minZ();
            default -> bounds.maxZ() - ys[at];
        };
    }
}
