package com.hunterbuddy.behavior.hunter.flight.takeoff;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

final class HunterVoidAhead {
    private static final int REACH = 2;
    private static final int DROP = 4;

    private HunterVoidAhead() {}

    static boolean inOwnShaft(WorldReader world, BlockPos feet, Predicate<BlockPos> ownShaft) {
        for (float yaw = 0; yaw < 360; yaw += 90) if (at(world, feet, yaw) && ownShaft.test(cellAhead(feet, yaw))) return true;
        return false;
    }

    private static BlockPos cellAhead(BlockPos feet, float yaw) {
        double angle = Math.toRadians(yaw);
        return BlockPos.ofFloored(feet.getX() + 0.5 - Math.sin(angle) * REACH, feet.getY(), feet.getZ() + 0.5 + Math.cos(angle) * REACH);
    }

    private static boolean at(WorldReader world, BlockPos feet, float yaw) {
        BlockPos ahead = cellAhead(feet, yaw);
        for (int below = 1; below <= DROP; below++) {
            BlockPos cell = ahead.down(below);
            if (!world.inBounds(cell) || !world.loaded(cell)
                || !world.state(cell).getCollisionShape(world.client().world, cell).isEmpty()) return false;
        }
        return true;
    }
}
