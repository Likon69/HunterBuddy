package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public record HunterPortalSite(BlockPos origin, Direction along, Direction front, List<BlockPos> frame, BlockPos stand, boolean corners) {
    private static final int INTERIOR_WIDTH = 2;
    private static final int INTERIOR_HEIGHT = 3;
    public static final double BODY_HALF_WIDTH = 0.3;
    private static final double BODY_HEIGHT = 1.8;
    public static final double CELL_CENTRE = 0.5;
    public static final double CENTRING_REACH = CELL_CENTRE - BODY_HALF_WIDTH;

    public static HunterPortalSite aerial(WorldReader world, BlockPos feet, Direction direction, Predicate<BlockPos> pending) {
        HunterPortalSite lowered = loweredSite(world, feet, direction, pending);
        return lowered != null ? lowered : levelSite(world, feet, direction, pending);
    }

    private static HunterPortalSite loweredSite(WorldReader world, BlockPos feet, Direction direction, Predicate<BlockPos> pending) {
        BlockPos origin = feet.offset(direction, 2).down();
        return fits(world, origin, direction, pending) && approachFree(world, feet.offset(direction), pending) ? placed(origin, direction, origin.up()) : null;
    }

    private static HunterPortalSite levelSite(WorldReader world, BlockPos feet, Direction direction, Predicate<BlockPos> pending) {
        BlockPos origin = feet.offset(direction, 2);
        return fits(world, origin, direction, pending) && approachFree(world, feet.offset(direction), pending) ? placed(origin, direction, origin) : null;
    }

    private static boolean fits(WorldReader world, BlockPos origin, Direction direction, Predicate<BlockPos> pending) {
        if (HunterDimension.hasCeiling(world) && (origin.getY() < 2 || origin.getY() + 4 >= 127)) return false;
        if (!dry(world, origin)) return false;
        Direction along = direction.rotateYClockwise();
        return frame(origin, along, false).stream().allMatch(pos -> frameCell(world, pos)) && interiorClear(world, origin, along, pending);
    }

    private static HunterPortalSite placed(BlockPos origin, Direction direction, BlockPos standBase) {
        Direction along = direction.rotateYClockwise();
        Direction front = direction.getOpposite();
        return new HunterPortalSite(origin.toImmutable(), along, front, frame(origin, along, false), standBase.offset(front, 2), false);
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

    public boolean bodyOverlaps(double x, double y, double z) {
        return frame.stream().anyMatch(pos -> x + BODY_HALF_WIDTH > pos.getX() && x - BODY_HALF_WIDTH < pos.getX() + 1
            && z + BODY_HALF_WIDTH > pos.getZ() && z - BODY_HALF_WIDTH < pos.getZ() + 1 && y + BODY_HEIGHT > pos.getY() && y < pos.getY() + 1);
    }

    public BlockPos clearStandCell(BlockPos feet, Predicate<BlockPos> standable) {
        List<BlockPos> candidates = new ArrayList<>(List.of(feet));
        for (Direction side : Direction.Type.HORIZONTAL) candidates.add(feet.offset(side));
        return candidates.stream().filter(cell -> !bodyOverlaps(cell.getX() + CELL_CENTRE, cell.getY(), cell.getZ() + CELL_CENTRE) && standable.test(cell)).findFirst().orElse(null);
    }

    public List<BlockPos> blockedInterior(WorldReader world) {
        return interior(origin, along).stream().filter(pos -> !interiorCell(world, pos)).toList();
    }

    private static List<BlockPos> interior(BlockPos origin, Direction along) {
        List<BlockPos> cells = new ArrayList<>();
        for (int x = 0; x < INTERIOR_WIDTH; x++) for (int y = 1; y <= INTERIOR_HEIGHT; y++) cells.add(origin.offset(along, x).up(y));
        return cells;
    }

    private static boolean interiorClear(WorldReader world, BlockPos origin, Direction along, Predicate<BlockPos> pending) {
        return interior(origin, along).stream().allMatch(pos -> !pending.test(pos) && interiorCell(world, pos));
    }

    private static boolean approachFree(WorldReader world, BlockPos approach, Predicate<BlockPos> pending) {
        return Stream.of(approach, approach.up(), approach.up(2)).allMatch(pos -> air(world, pos) && !pending.test(pos));
    }

    private static boolean interiorCell(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && (world.state(pos).isAir() || world.state(pos).isIn(BlockTags.FIRE));
    }

    public static boolean air(WorldReader world, BlockPos pos) { return world.inBounds(pos) && world.loaded(pos) && world.state(pos).isAir(); }
}
