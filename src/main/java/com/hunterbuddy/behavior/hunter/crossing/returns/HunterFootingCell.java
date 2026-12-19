package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalGeometry;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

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
        Direction normal = shape.along().getClockWise();
        double offset = (x - shape.base().getX() - 0.5) * normal.getStepX() + (z - shape.base().getZ() - 0.5) * normal.getStepZ();
        return offset >= 0 ? normal : normal.getOpposite();
    }

    private static HunterFootingCell at(WorldReader world, HunterPortalShape shape, Direction side, int column) {
        BlockPos stand = shape.base().relative(side).relative(shape.along(), column);
        boolean free = world.inBounds(stand.below()) && world.loaded(stand) && world.state(stand.below()).canBeReplaced()
            && world.state(stand).canBeReplaced() && world.state(stand.above()).canBeReplaced();
        return free ? new HunterFootingCell(stand.below(), stand, side) : null;
    }

    private static boolean groundBeside(WorldReader world, HunterPortalShape shape, Direction side) {
        for (int column = 0; column < shape.width(); column++) {
            if (HunterPortalGeometry.supported(world, shape.base().relative(side).relative(shape.along(), column))) return true;
        }
        return false;
    }

    public String sideLetter() {
        return side.getSerializedName().substring(0, 1);
    }
}
