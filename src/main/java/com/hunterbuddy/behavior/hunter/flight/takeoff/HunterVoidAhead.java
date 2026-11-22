package com.hunterbuddy.behavior.hunter.flight.takeoff;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.util.math.BlockPos;

final class HunterVoidAhead {
    private static final int REACH = 2;
    private static final int DROP = 4;

    private HunterVoidAhead() {}

    static boolean at(WorldReader world, BlockPos feet, float yaw) {
        double angle = Math.toRadians(yaw);
        BlockPos ahead = BlockPos.ofFloored(feet.getX() + 0.5 - Math.sin(angle) * REACH, feet.getY(), feet.getZ() + 0.5 + Math.cos(angle) * REACH);
        for (int below = 1; below <= DROP; below++) {
            BlockPos cell = ahead.down(below);
            if (!world.inBounds(cell) || !world.loaded(cell)
                || !world.state(cell).getCollisionShape(world.client().world, cell).isEmpty()) return false;
        }
        return true;
    }
}
