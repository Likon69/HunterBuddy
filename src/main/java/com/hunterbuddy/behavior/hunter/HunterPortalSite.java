package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.mc.WorldReader;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public record HunterPortalSite(BlockPos origin, Direction along, Direction front, List<BlockPos> frame, BlockPos stand, boolean corners) {
    public static HunterPortalSite supported(WorldReader world, BlockPos origin, Direction along, Direction front, boolean corners) {
        if (origin.getY() < 2 || origin.getY() + 4 >= 127 || !dry(world, origin)) return null;
        List<BlockPos> frame = frame(origin, along, corners);
        for (int x = -1; x <= 2; x++) {
            BlockPos floor = origin.offset(along, x).down();
            if (!solid(world, floor)) return null;
            for (int y = 0; y < 5; y++) {
                BlockPos pos = origin.offset(along, x).up(y);
                if (!air(world, pos) || !air(world, pos.offset(front))) return null;
            }
        }
        if (!corners) for (BlockPos pos : frame) if (!solid(world, pos.offset(front.getOpposite()))) return null;
        BlockPos stand = origin.offset(front, 2);
        if (!solid(world, stand.down()) || !air(world, stand) || !air(world, stand.up())) return null;
        for (BlockPos pos : frame) if (!dry(world, pos)) return null;
        return new HunterPortalSite(origin.toImmutable(), along, front, List.copyOf(frame), stand, corners);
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

    private static boolean solid(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && world.state(pos).isFullCube(world.client().world, pos)
            && world.state(pos).getFluidState().isEmpty() && !world.state(pos).isOf(Blocks.MAGMA_BLOCK);
    }
    static boolean air(WorldReader world, BlockPos pos) { return world.inBounds(pos) && world.loaded(pos) && world.state(pos).isAir(); }
}
