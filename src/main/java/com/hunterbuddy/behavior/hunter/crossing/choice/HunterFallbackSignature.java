package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalSite;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class HunterFallbackSignature {
    private static final int REACH = 3;
    private static final int[] SIDES = {-1, 1};
    private static final int[] ENDS = {-1, 2};

    public boolean complete(WorldReader world, BlockPos base) {
        for (int dx : new int[] {-REACH, REACH}) for (int dz : new int[] {-REACH, REACH}) {
            if (!world.loaded(base.add(dx, 0, dz))) return false;
        }
        return true;
    }

    public boolean matches(WorldReader world, BlockPos base, Direction along) {
        Direction side = along == Direction.EAST ? Direction.SOUTH : Direction.EAST;
        for (int i = -1; i <= 2; i++) {
            BlockPos column = base.offset(along, i);
            if (!HunterPortalShape.obsidian(world, column.down()) || !HunterPortalShape.obsidian(world, column.up(3))) return false;
        }
        for (int height = 0; height < 3; height++) for (int end : ENDS) {
            if (!HunterPortalShape.obsidian(world, base.offset(along, end).up(height))) return false;
        }
        for (int i = 0; i < 2; i++) for (int direction : SIDES) {
            BlockPos column = base.offset(along, i).offset(side, direction);
            if (!HunterPortalShape.obsidian(world, column.down()) || !enclosed(world, column.up(3))) return false;
            for (int height = 0; height < 3; height++) {
                if (!HunterPortalSite.air(world, column.up(height)) || !enclosed(world, column.offset(side, direction).up(height))) return false;
            }
        }
        for (int direction : SIDES) for (int end : ENDS) for (int height = 0; height < 3; height++) {
            if (!enclosed(world, base.offset(along, end).offset(side, direction).up(height))) return false;
        }
        return true;
    }

    private boolean enclosed(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && !world.state(pos).isAir() && world.state(pos).getFluidState().isEmpty();
    }
}
