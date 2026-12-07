package com.hunterbuddy.modules.highwaynav.drive;

import com.hunterbuddy.modules.highwaynav.network.Vec2d;

final class HighwayHeading {
    private HighwayHeading() {}

    static float yawToward(double fromX, double fromZ, Vec2d target) {
        return (float) Math.toDegrees(Math.atan2(-(target.x() - fromX), target.z() - fromZ));
    }
}
