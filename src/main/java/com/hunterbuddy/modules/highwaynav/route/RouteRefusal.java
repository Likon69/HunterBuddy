package com.hunterbuddy.modules.highwaynav.route;

final class RouteRefusal {
    private RouteRefusal() {}

    static String tooFar(HighwaySnap.Snap nearest, double distance, double reach) {
        return String.format("You are %.0f blocks from the nearest highway (%s); go to (%.0f, %.0f) or get within %.0f blocks of a highway first.",
            distance, nearest.highway().name(), nearest.point().x(), nearest.point().z(), reach);
    }

    static String noRoute(double goalX, double goalZ) {
        return String.format("No highway route to %.0f, %.0f.", goalX, goalZ);
    }
}
