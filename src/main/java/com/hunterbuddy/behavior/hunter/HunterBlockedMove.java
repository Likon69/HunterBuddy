package com.hunterbuddy.behavior.hunter;

import net.minecraft.util.math.BlockPos;

record HunterBlockedMove(BlockPos target, HunterPathReason reason, long notedAt) {
    boolean matches(BlockPos point) {
        return point != null && point.getX() == target.getX() && point.getZ() == target.getZ();
    }
}
