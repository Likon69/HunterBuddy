package com.hunterbuddy.behavior.hunter;

import net.minecraft.util.math.BlockPos;

record HunterBlockedMove(BlockPos target, HunterPathReason reason, long notedAt) {
    boolean matches(BlockPos point) {
        return point != null && sameColumn(point, target);
    }

    static boolean sameColumn(BlockPos first, BlockPos second) {
        return first.getX() == second.getX() && first.getZ() == second.getZ();
    }
}
