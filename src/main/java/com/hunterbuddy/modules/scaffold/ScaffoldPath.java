package com.hunterbuddy.modules.scaffold;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

record ScaffoldPath(Vec3 feet, Vec3 direction) {
    static ScaffoldPath create(Vec3 position, Vec3 velocity, Vec3 input, boolean predict) {
        Vec3 motion = new Vec3(velocity.x, 0, velocity.z);
        Vec3 direction = motion.lengthSqr() > 0.000001 ? motion.normalize() : input.normalize();
        return new ScaffoldPath(predict ? position.add(velocity) : position, direction);
    }

    BlockPos at(double distance) {
        return BlockPos.containing(feet.x + direction.x * distance, feet.y - 0.01, feet.z + direction.z * distance);
    }
}
