package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.nodes.world.BlockReach;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

final class HunterAscentCeiling {
    private static final double COLLISION_EPSILON = 1.0E-6;

    private HunterAscentCeiling() {}

    static List<BlockPos> cells(double maxY, Vec3d eye, double reach, Predicate<BlockPos> full) {
        int x = (int) Math.floor(eye.x), z = (int) Math.floor(eye.z);
        List<BlockPos> found = new ArrayList<>();
        for (int y = (int) Math.floor(maxY + COLLISION_EPSILON); rowReachable(y, eye, reach); y++) {
            BlockPos pos = new BlockPos(x, y, z);
            if (BlockReach.within(eye, pos, reach) && full.test(pos)) found.add(pos);
        }
        return found;
    }

    private static boolean rowReachable(int y, Vec3d eye, double reach) {
        double gap = Math.max(Math.max(y - eye.y, eye.y - (y + 1)), 0);
        return gap < reach;
    }
}
