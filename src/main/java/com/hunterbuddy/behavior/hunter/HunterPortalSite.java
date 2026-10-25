package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.mc.WorldReader;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public record HunterPortalSite(BlockPos origin, Direction along, Direction front, List<BlockPos> frame, BlockPos stand, boolean corners) {
    private static final int INTERIOR_WIDTH = 2;
    private static final int INTERIOR_HEIGHT = 3;

    public static HunterPortalSite aerial(WorldReader world, BlockPos feet, Direction direction) {
        BlockPos origin = feet.offset(direction, 2);
        if (HunterDimension.hasCeiling(world) && (origin.getY() < 2 || origin.getY() + 4 >= 127)) return null;
        if (!dry(world, origin)) return null;
        Direction along = direction.rotateYClockwise();
        List<BlockPos> frame = frame(origin, along, false);
        if (!frame.stream().allMatch(pos -> frameCell(world, pos)) || !interiorClear(world, origin, along)) return null;
        BlockPos approach = feet.offset(direction);
        if (!air(world, approach) || !air(world, approach.up()) || !air(world, approach.up(2))) return null;
        Direction front = direction.getOpposite();
        return new HunterPortalSite(origin.toImmutable(), along, front, frame, origin.offset(front, 2), false);
    }

    public static List<BlockPos> frame(BlockPos origin, Direction along, boolean corners) {
        List<BlockPos> frame = new ArrayList<>();
        frame.add(origin); frame.add(origin.offset(along));
        if (corners) { frame.add(origin.offset(along, -1)); frame.add(origin.offset(along, 2)); }
        for (int y = 1; y <= 3; y++) frame.add(origin.offset(along, -1).up(y));
        for (int y = 1; y <= 3; y++) frame.add(origin.offset(along, 2).up(y));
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

    private static boolean frameCell(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && (world.state(pos).isReplaceable() || world.state(pos).isOf(Blocks.OBSIDIAN));
    }

    private static boolean interiorClear(WorldReader world, BlockPos origin, Direction along) {
        for (int x = 0; x < INTERIOR_WIDTH; x++) for (int y = 1; y <= INTERIOR_HEIGHT; y++) if (!interiorCell(world, origin.offset(along, x).up(y))) return false;
        return true;
    }

    private static boolean interiorCell(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && (world.state(pos).isAir() || world.state(pos).isIn(BlockTags.FIRE));
    }

    static boolean air(WorldReader world, BlockPos pos) { return world.inBounds(pos) && world.loaded(pos) && world.state(pos).isAir(); }
}
