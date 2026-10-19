package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.mc.WorldReader;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public record HunterPortalSite(BlockPos origin, Direction along, Direction front, List<BlockPos> frame, BlockPos stand, boolean corners) {
    public static HunterPortalSite free(WorldReader world, BlockPos feet, Direction direction) {
        BlockPos origin = feet.offset(direction, 2);
        if (world.identity().dimensionKey().equals("minecraft:the_nether") && (origin.getY() < 2 || origin.getY() + 4 >= 127)) return null;
        if (!dry(world, origin)) return null;
        Direction along = direction.rotateYClockwise();
        List<BlockPos> frame = frame(origin, along, false);
        for (BlockPos pos : frame) if (!air(world, pos)) return null;
        for (int x = 0; x < 2; x++) for (int y = 1; y <= 3; y++) if (!air(world, origin.offset(along, x).up(y))) return null;
        BlockPos approach = feet.offset(direction);
        if (!solid(world, approach.down()) || !air(world, approach) || !air(world, approach.up())) return null;
        Direction front = direction.getOpposite();
        return new HunterPortalSite(origin.toImmutable(), along, front, frame, origin.offset(front, 2), false);
    }

    public static List<BlockPos> frame(BlockPos origin, Direction along, boolean corners) {
        List<BlockPos> frame = new ArrayList<>();
        frame.add(origin); frame.add(origin.offset(along));
        if (corners) { frame.add(origin.offset(along, -1)); frame.add(origin.offset(along, 2)); }
        for (int y = 1; y <= 3; y++) { frame.add(origin.offset(along, -1).up(y)); frame.add(origin.offset(along, 2).up(y)); }
        if (corners) {
            frame.add(origin.offset(along, -1).up(4)); frame.add(origin.offset(along, 2).up(4));
            frame.add(origin.offset(along).up(4)); frame.add(origin.up(4));
        } else {
            frame.add(origin.up(4)); frame.add(origin.offset(along).up(4));
        }
        return List.copyOf(frame);
    }

    public static boolean dry(WorldReader world, BlockPos center) {
        for (int x = -3; x <= 3; x++) for (int y = -3; y <= 3; y++) for (int z = -3; z <= 3; z++) {
            BlockPos pos = center.add(x, y, z);
            if (!world.inBounds(pos) || !world.loaded(pos) || world.state(pos).isOf(Blocks.LAVA)) return false;
        }
        return true;
    }

    static boolean solid(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && world.state(pos).isFullCube(world.client().world, pos)
            && world.state(pos).getFluidState().isEmpty() && !world.state(pos).isOf(Blocks.MAGMA_BLOCK);
    }
    static boolean air(WorldReader world, BlockPos pos) { return world.inBounds(pos) && world.loaded(pos) && world.state(pos).isAir(); }
}
