package com.hunterbuddy.behavior.hunter.flight.recovery;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathReason;
import net.minecraft.util.math.BlockPos;

public record HunterBlockedMove(BlockPos target, HunterPathReason reason, long notedAt) {
    public boolean matches(BlockPos point) {
        return point != null && sameColumn(point, target);
    }

    public static boolean sameColumn(BlockPos first, BlockPos second) {
        return first.getX() == second.getX() && first.getZ() == second.getZ();
    }
}
