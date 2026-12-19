package com.hunterbuddy.render;

import net.minecraft.world.phys.Vec3;

public record DroneShotContext(Vec3 focus, Vec3 level, double side, double age, double orbitAngle,
                               double distance, Vec3 anchor, double surface, double duration,
                               double chaseSide, Vec3 interest) {
    public Vec3 right() {
        return new Vec3(-level.z, 0.0, level.x);
    }
}
