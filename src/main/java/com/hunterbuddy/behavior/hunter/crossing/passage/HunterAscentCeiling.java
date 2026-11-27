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

    static List<BlockPos> cells(double minX, double maxX, double minZ, double maxZ, double maxY, Vec3d eye, double reach, Predicate<BlockPos> full) {
        List<int[]> columns = columns(minX, maxX, minZ, maxZ, eye);
        List<BlockPos> found = new ArrayList<>();
        for (int y = (int) Math.floor(maxY + COLLISION_EPSILON); rowReachable(y, eye, reach); y++) {
            for (int[] column : columns) {
                BlockPos pos = new BlockPos(column[0], y, column[1]);
                if (BlockReach.within(eye, pos, reach) && full.test(pos)) found.add(pos);
            }
        }
        return found;
    }

    static List<int[]> columns(double minX, double maxX, double minZ, double maxZ, Vec3d eye) {
        List<int[]> columns = new ArrayList<>();
        int[] eyes = {(int) Math.floor(eye.x), (int) Math.floor(eye.z)};
        columns.add(eyes);
        for (int x = (int) Math.floor(minX + COLLISION_EPSILON); x <= (int) Math.floor(maxX - COLLISION_EPSILON); x++) {
            for (int z = (int) Math.floor(minZ + COLLISION_EPSILON); z <= (int) Math.floor(maxZ - COLLISION_EPSILON); z++) {
                if (x != eyes[0] || z != eyes[1]) columns.add(new int[] {x, z});
            }
        }
        return columns;
    }

    private static boolean rowReachable(int y, Vec3d eye, double reach) {
        double gap = Math.max(Math.max(y - eye.y, eye.y - (y + 1)), 0);
        return gap < reach;
    }
}
