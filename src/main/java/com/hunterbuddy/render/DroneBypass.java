package com.hunterbuddy.render;

import net.minecraft.world.phys.Vec3;

public final class DroneBypass {
    private DroneBypass() {}

    public static Vec3 axis(Vec3 from, Vec3 to, Vec3 fallback) {
        Vec3 way = to.subtract(from);
        double flat = Math.hypot(way.x, way.z);
        Vec3 axis = flat > 1.0e-3 ? new Vec3(-way.z / flat, 0.0, way.x / flat) : fallback;

        double span = way.lengthSqr();
        double along = span > 1.0e-9 ? Math.max(0.0, Math.min(1.0, -from.dot(way) / span)) : 0.0;
        Vec3 closest = from.add(way.scale(along));
        return closest.dot(axis) < 0.0 ? axis.scale(-1.0) : axis;
    }

    public static Vec3 apply(Vec3 point, Vec3 axis, double minimum) {
        double length = point.length();
        return length >= minimum ? point : point.add(axis.scale(minimum - length));
    }
}
