package com.hunterbuddy.behavior.hunter.map.atlas;

final class HunterAtlasStroke {
    private double x1, y1, x2, y2;
    double x1() { return x1; }
    double y1() { return y1; }
    double x2() { return x2; }
    double y2() { return y2; }

    void place(double x1, double y1, double x2, double y2) {
        this.x1 = x1;
        this.y1 = y1;
        this.x2 = x2;
        this.y2 = y2;
    }

    boolean clip(HunterAtlasData.Bounds bounds) {
        double dx = x2 - x1, dy = y2 - y1;
        double enter = 0, leave = 1;
        for (int side = 0; side < 4; side++) {
            double p = switch (side) { case 0 -> -dx; case 1 -> dx; case 2 -> -dy; default -> dy; };
            double q = switch (side) { case 0 -> x1 - bounds.minX(); case 1 -> bounds.maxX() - x1; case 2 -> y1 - bounds.minZ(); default -> bounds.maxZ() - y1; };
            if (p == 0 && q < 0) return false;
            if (p == 0) continue;
            double at = q / p;
            if (p < 0) enter = Math.max(enter, at);
            else leave = Math.min(leave, at);
        }
        if (enter > leave) return false;
        place(x1 + dx * enter, y1 + dy * enter, x1 + dx * leave, y1 + dy * leave);
        return true;
    }
}
