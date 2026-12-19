package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalSite;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

public final class HunterFallbackSignature {
    private static final int REACH = 3;
    private static final int[] SIDES = {-1, 1};
    private static final int[] ENDS = {-1, 2};

    public boolean complete(WorldReader world, BlockPos base) {
        for (int dx : new int[] {-REACH, REACH}) for (int dz : new int[] {-REACH, REACH}) {
            if (!world.loaded(base.offset(dx, 0, dz))) return false;
        }
        return true;
    }

    public boolean matches(WorldReader world, BlockPos base, Direction along) {
        Direction side = along == Direction.EAST ? Direction.SOUTH : Direction.EAST;
        for (int i = -1; i <= 2; i++) {
            BlockPos column = base.relative(along, i);
            if (!HunterPortalShape.obsidian(world, column.below()) || !HunterPortalShape.obsidian(world, column.above(3))) return false;
        }
        for (int height = 0; height < 3; height++) for (int end : ENDS) {
            if (!HunterPortalShape.obsidian(world, base.relative(along, end).above(height))) return false;
        }
        for (int i = 0; i < 2; i++) for (int direction : SIDES) {
            BlockPos column = base.relative(along, i).relative(side, direction);
            if (!HunterPortalShape.obsidian(world, column.below()) || !enclosed(world, column.above(3))) return false;
            for (int height = 0; height < 3; height++) {
                if (!HunterPortalSite.air(world, column.above(height)) || !enclosed(world, column.relative(side, direction).above(height))) return false;
            }
        }
        for (int direction : SIDES) for (int end : ENDS) for (int height = 0; height < 3; height++) {
            if (!enclosed(world, base.relative(along, end).relative(side, direction).above(height))) return false;
        }
        return true;
    }

    private boolean enclosed(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && !world.state(pos).isAir() && world.state(pos).getFluidState().isEmpty();
    }
}
