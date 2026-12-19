package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;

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
        BlockPos origin = feet.relative(direction, 2).below();
        return fits(world, origin, direction, pending) && approachFree(world, feet.relative(direction), pending) ? placed(origin, direction, origin.above()) : null;
    }

    private static HunterPortalSite levelSite(WorldReader world, BlockPos feet, Direction direction, Predicate<BlockPos> pending) {
        BlockPos origin = feet.relative(direction, 2);
        return fits(world, origin, direction, pending) && approachFree(world, feet.relative(direction), pending) ? placed(origin, direction, origin) : null;
    }

    private static boolean fits(WorldReader world, BlockPos origin, Direction direction, Predicate<BlockPos> pending) {
        if (HunterDimension.hasCeiling(world) && (origin.getY() < 2 || origin.getY() + 4 >= 127)) return false;
        if (!dry(world, origin)) return false;
        Direction along = direction.getClockWise();
        return frame(origin, along, false).stream().allMatch(pos -> frameCell(world, pos)) && interiorClear(world, origin, along, pending);
    }

    private static HunterPortalSite placed(BlockPos origin, Direction direction, BlockPos standBase) {
        Direction along = direction.getClockWise();
        Direction front = direction.getOpposite();
        return new HunterPortalSite(origin.immutable(), along, front, frame(origin, along, false), standBase.relative(front, 2), false);
    }

    public static List<BlockPos> frame(BlockPos origin, Direction along, boolean corners) {
        List<BlockPos> frame = new ArrayList<>();
        frame.add(origin); frame.add(origin.relative(along));
        if (corners) { frame.add(origin.relative(along, -1)); frame.add(origin.relative(along, 2)); }
        for (int y = 1; y <= 3; y++) frame.add(origin.relative(along, -1).above(y));
        for (int y = 1; y <= 3; y++) frame.add(origin.relative(along, 2).above(y));
        if (corners) {
            frame.add(origin.relative(along, -1).above(4)); frame.add(origin.relative(along, 2).above(4));
            frame.add(origin.relative(along).above(4)); frame.add(origin.above(4));
        } else {
            frame.add(origin.above(4)); frame.add(origin.relative(along).above(4));
        }
        return List.copyOf(frame);
    }

    public static boolean dry(WorldReader world, BlockPos center) {
        for (int x = -3; x <= 3; x++) for (int y = -3; y <= 3; y++) for (int z = -3; z <= 3; z++) {
            BlockPos pos = center.offset(x, y, z);
            if (!world.inBounds(pos) || !world.loaded(pos) || world.state(pos).is(Blocks.LAVA)) return false;
        }
        return true;
    }

    private static boolean frameCell(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && (world.state(pos).canBeReplaced() || world.state(pos).is(Blocks.OBSIDIAN));
    }

    public boolean bodyOverlaps(double x, double y, double z) {
        return frame.stream().anyMatch(pos -> x + BODY_HALF_WIDTH > pos.getX() && x - BODY_HALF_WIDTH < pos.getX() + 1
            && z + BODY_HALF_WIDTH > pos.getZ() && z - BODY_HALF_WIDTH < pos.getZ() + 1 && y + BODY_HEIGHT > pos.getY() && y < pos.getY() + 1);
    }

    public BlockPos clearStandCell(BlockPos feet, Predicate<BlockPos> standable) {
        List<BlockPos> candidates = new ArrayList<>(List.of(feet));
        for (Direction side : Direction.Plane.HORIZONTAL) candidates.add(feet.relative(side));
        return candidates.stream().filter(cell -> !bodyOverlaps(cell.getX() + CELL_CENTRE, cell.getY(), cell.getZ() + CELL_CENTRE) && standable.test(cell)).findFirst().orElse(null);
    }

    public List<BlockPos> blockedInterior(WorldReader world) {
        return interior(origin, along).stream().filter(pos -> !interiorCell(world, pos)).toList();
    }

    private static List<BlockPos> interior(BlockPos origin, Direction along) {
        List<BlockPos> cells = new ArrayList<>();
        for (int x = 0; x < INTERIOR_WIDTH; x++) for (int y = 1; y <= INTERIOR_HEIGHT; y++) cells.add(origin.relative(along, x).above(y));
        return cells;
    }

    private static boolean interiorClear(WorldReader world, BlockPos origin, Direction along, Predicate<BlockPos> pending) {
        return interior(origin, along).stream().allMatch(pos -> !pending.test(pos) && interiorCell(world, pos));
    }

    private static boolean approachFree(WorldReader world, BlockPos approach, Predicate<BlockPos> pending) {
        return Stream.of(approach, approach.above(), approach.above(2)).allMatch(pos -> air(world, pos) && !pending.test(pos));
    }

    private static boolean interiorCell(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && (world.state(pos).isAir() || world.state(pos).is(BlockTags.FIRE));
    }

    public static boolean air(WorldReader world, BlockPos pos) { return world.inBounds(pos) && world.loaded(pos) && world.state(pos).isAir(); }
}
