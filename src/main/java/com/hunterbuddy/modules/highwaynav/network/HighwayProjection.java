package com.hunterbuddy.modules.highwaynav.network;

public final class HighwayProjection {
    private HighwayProjection() {}

    public static Vec2d nearest(Highway highway, double x, double z) {
        return switch (highway.type()) {
            case CARDINAL, RING_ROAD, GRID -> highway.isHorizontal()
                ? new Vec2d(highway.clampRunning(x), highway.constCoord())
                : new Vec2d(highway.constCoord(), highway.clampRunning(z));
            case DIAGONAL -> highway.isHorizontal() ? new Vec2d((x - z) / 2.0, -(x - z) / 2.0) : new Vec2d((x + z) / 2.0, (x + z) / 2.0);
            case DIAMOND -> {
                boolean sum = highway.isHorizontal();
                double cx = highway.clampRunning(sum ? (x - z + highway.constCoord()) / 2.0 : (x + z + highway.constCoord()) / 2.0);
                yield new Vec2d(cx, sum ? highway.constCoord() - cx : cx - highway.constCoord());
            }
        };
    }
}
