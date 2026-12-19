package com.hunterbuddy.behavior.nodes.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

public final class BlockReach {
    private BlockReach() {}

    public static double distanceSquared(Vec3 eye, BlockPos pos) {
        double dx = axis(eye.x, pos.getX());
        double dy = axis(eye.y, pos.getY());
        double dz = axis(eye.z, pos.getZ());
        return dx * dx + dy * dy + dz * dz;
    }

    public static boolean within(Vec3 eye, BlockPos pos, double range) { return distanceSquared(eye, pos) < range * range; }

    private static double axis(double eye, int cell) { return Math.max(Math.max(cell - eye, eye - (cell + 1)), 0); }
}
