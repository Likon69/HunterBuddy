package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

public final class HunterPortalAccess {
    private static final int APPROACH_DISTANCE = 3;
    private static final int DRY_RADIUS = 3;

    private HunterPortalAccess() {}

    public static boolean refuted(WorldReader world, HunterPortal portal) {
        BlockPos point = HunterPortalGeometry.portalPoint(portal);
        if (!world.loaded(point)) return false;
        HunterPortalShape shape = HunterPortalShape.nearby(world, point);
        if (shape == null) return true;
        Direction front = shape.along() == Direction.EAST ? Direction.NORTH : Direction.EAST;
        boolean unproven = false;
        for (Direction side : new Direction[] {front, front.getOpposite()}) for (int distance = 1; distance <= APPROACH_DISTANCE; distance++) {
            BlockPos cell = shape.base().relative(side, distance);
            if (editable(world, cell)) return false;
            if (!surroundingsLoaded(world, cell)) unproven = true;
        }
        return !unproven;
    }

    private static boolean editable(WorldReader world, BlockPos cell) {
        return HunterPortalSite.dry(world, cell) && world.state(cell).getFluidState().isEmpty() && world.state(cell.above()).getFluidState().isEmpty()
            && world.state(cell.below()).getFluidState().isEmpty();
    }

    private static boolean surroundingsLoaded(WorldReader world, BlockPos cell) {
        return world.loaded(cell.offset(-DRY_RADIUS, 0, -DRY_RADIUS)) && world.loaded(cell.offset(DRY_RADIUS, 0, -DRY_RADIUS))
            && world.loaded(cell.offset(-DRY_RADIUS, 0, DRY_RADIUS)) && world.loaded(cell.offset(DRY_RADIUS, 0, DRY_RADIUS));
    }
}
