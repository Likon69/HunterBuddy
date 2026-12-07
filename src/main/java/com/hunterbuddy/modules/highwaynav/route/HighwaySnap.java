package com.hunterbuddy.modules.highwaynav.route;

import com.hunterbuddy.modules.highwaynav.network.Highway;
import com.hunterbuddy.modules.highwaynav.network.HighwayNetwork;
import com.hunterbuddy.modules.highwaynav.network.HighwayProjection;
import com.hunterbuddy.modules.highwaynav.network.Vec2d;

final class HighwaySnap {
    record Snap(Vec2d point, Highway highway) {}

    private HighwaySnap() {}

    static Snap nearest(double x, double z) {
        Vec2d position = new Vec2d(x, z);
        Snap best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Highway highway : HighwayNetwork.HIGHWAYS) {
            Vec2d point = HighwayProjection.nearest(highway, x, z);
            double distance = HighwayNetwork.dist(point, position);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = new Snap(point, highway);
            }
        }
        return best;
    }
}
