package com.hunterbuddy.behavior.hunter.crossing.portals;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

final class HunterPortalExitCell {
    private static final int MAX_EXIT_DISTANCE = 3;

    private HunterPortalExitCell() {}

    static BlockPos find(BlockPos base, Direction front, Predicate<BlockPos> dry, Predicate<BlockPos> water) {
        BlockPos exit = first(base, front, dry);
        return exit != null ? exit : first(base, front, water);
    }

    private static BlockPos first(BlockPos base, Direction front, Predicate<BlockPos> valid) {
        for (Direction side : new Direction[] {front, front.getOpposite()}) for (int distance = 1; distance <= MAX_EXIT_DISTANCE; distance++) {
            BlockPos cell = base.relative(side, distance);
            if (valid.test(cell)) return cell;
        }
        return null;
    }
}
