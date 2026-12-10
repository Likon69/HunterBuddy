package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalGeometry;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public record HunterFootingCell(BlockPos block, BlockPos stand, Direction side) {
    public static HunterFootingCell find(WorldReader world, HunterPortalShape shape, double x, double z) {
        Direction preferred = preferredSide(shape, x, z);
        if (groundBeside(world, shape, preferred) || groundBeside(world, shape, preferred.getOpposite())) return null;
        return replaceableBeside(world, shape, x, z);
    }

    public static HunterFootingCell replaceableBeside(WorldReader world, HunterPortalShape shape, double x, double z) {
        Direction preferred = preferredSide(shape, x, z);
        int column = Math.clamp((int) Math.floor(shape.along() == Direction.EAST ? x - shape.base().getX() : z - shape.base().getZ()), 0, shape.width() - 1);
        HunterFootingCell cell = at(world, shape, preferred, column);
        return cell != null ? cell : at(world, shape, preferred.getOpposite(), column);
    }

    private static Direction preferredSide(HunterPortalShape shape, double x, double z) {
        Direction normal = shape.along().rotateYClockwise();
        double offset = (x - shape.base().getX() - 0.5) * normal.getOffsetX() + (z - shape.base().getZ() - 0.5) * normal.getOffsetZ();
        return offset >= 0 ? normal : normal.getOpposite();
    }

    private static HunterFootingCell at(WorldReader world, HunterPortalShape shape, Direction side, int column) {
        BlockPos stand = shape.base().offset(side).offset(shape.along(), column);
        boolean free = world.inBounds(stand.down()) && world.loaded(stand) && world.state(stand.down()).isReplaceable()
            && world.state(stand).isReplaceable() && world.state(stand.up()).isReplaceable();
        return free ? new HunterFootingCell(stand.down(), stand, side) : null;
    }

    private static boolean groundBeside(WorldReader world, HunterPortalShape shape, Direction side) {
        for (int column = 0; column < shape.width(); column++) {
            if (HunterPortalGeometry.supported(world, shape.base().offset(side).offset(shape.along(), column))) return true;
        }
        return false;
    }

    public String sideLetter() {
        return side.asString().substring(0, 1);
    }
}
