package com.hunterbuddy.modules.regear.util;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

final class YawMath {
    private static final double FULL_TURN = 360.0;
    private static final double AXIS_STEP = 45.0;

    private YawMath() {
    }

    static Vec3 yawToDirection(double yaw) {
        double radians = Math.toRadians(yaw);
        return new Vec3(-Math.sin(radians), 0.0, Math.cos(radians));
    }

    static Vec3 positionInDirection(Vec3 position, double yaw, double distance) {
        return position.add(yawToDirection(yaw).scale(distance));
    }

    static double distancePointToDirection(Vec3 point, Vec3 direction, @Nullable Vec3 start) {
        Vec3 unit = direction.normalize();
        Vec3 offset = point.subtract(start == null ? Vec3.ZERO : start);
        return offset.subtract(unit.scale(offset.dot(unit))).length();
    }

    static double angleOnAxis(double yaw) {
        double positive = yaw < 0.0 ? yaw + FULL_TURN : yaw;
        return Math.round(positive / AXIS_STEP) * AXIS_STEP;
    }
}
