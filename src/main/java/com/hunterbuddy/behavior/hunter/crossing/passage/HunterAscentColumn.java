package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.block.BlockState;
import net.minecraft.block.FallingBlock;
import com.hunterbuddy.behavior.resource.Outputs;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.FluidTags;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

public final class HunterAscentColumn {
    static final int UNKNOWN_BLOCKS = -1;
    static final int HEAD_CELLS_ABOVE_FEET = 2;
    private static final int SIDE_BLOCKS = 1;
    private static final int BODY_CELLS_ABOVE_FEET = 2;
    private static final int BODY_TOP_ROW = 1;

    public record Reading(int skyBlocks, BlockPos solid, boolean clear, boolean lava, boolean water, int falling, int solidBlocks, int airBlocks, List<BlockPos> ceiling) {}

    private HunterAscentColumn() {}

    public static Reading read(WorldReader world) {
        BlockPos feet = world.feet();
        int surfaceY = world.terrainTopY(feet);
        int sky = Math.max(0, surfaceY - feet.getY());
        int solidBlocks = 0;
        int airBlocks = 0;
        boolean lava = lavaAround(world);
        boolean water = false;
        int falling = 0;
        List<BlockPos> ceiling = ceiling(world);
        BlockPos solid = ceiling.isEmpty() ? null : ceiling.getFirst();
        for (int y = feet.getY(); y <= Math.min(surfaceY, world.topY() - 1); y++) {
            BlockPos pos = new BlockPos(feet.getX(), y, feet.getZ());
            if (!world.inBounds(pos) || !world.loaded(pos)) return new Reading(UNKNOWN_BLOCKS, solid, solidBlocks == 0, lava, water, falling, solidBlocks, airBlocks, ceiling);
            BlockState state = world.state(pos);
            FluidState fluid = state.getFluidState();
            lava |= fluid.isIn(FluidTags.LAVA);
            water |= fluid.isIn(FluidTags.WATER);
            if (state.getBlock() instanceof FallingBlock) falling++;
            if (y < feet.getY() + BODY_TOP_ROW) continue;
            if (full(world, pos)) solidBlocks++;
            else airBlocks++;
        }
        return new Reading(sky, solid, solidBlocks == 0, lava, water, falling, solidBlocks, airBlocks, ceiling);
    }

    static boolean outOfTheGround(WorldReader world) {
        BlockPos feet = world.feet();
        return world.loaded(feet) && feet.getY() >= world.terrainTopY(feet) && ceiling(world).isEmpty();
    }

    static boolean full(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && !world.state(pos).getCollisionShape(world.client().world, pos).isEmpty();
    }

    static List<BlockPos> ceiling(WorldReader world) {
        var player = world.client().player;
        Box box = player.getBoundingBox();
        return HunterAscentCeiling.cells(box.maxY, player.getEyePos(), player.getBlockInteractionRange(), pos -> full(world, pos));
    }

    static BlockPos headroomBlock(WorldReader world, int cells) {
        int limit = world.feet().getY() + cells;
        return ceiling(world).stream().filter(pos -> pos.getY() < limit).findFirst().orElse(null);
    }

    static boolean lavaAround(WorldReader world) {
        BlockPos feet = world.feet();
        for (int dx = -SIDE_BLOCKS; dx <= SIDE_BLOCKS; dx++) for (int dz = -SIDE_BLOCKS; dz <= SIDE_BLOCKS; dz++) {
            for (int up = 0; up <= BODY_CELLS_ABOVE_FEET; up++) {
                BlockPos pos = feet.add(dx, up, dz);
                if (world.inBounds(pos) && world.loaded(pos) && world.state(pos).getFluidState().isIn(FluidTags.LAVA)) return true;
            }
        }
        return false;
    }

    public static String protectedAbove(WorldReader world, Outputs outputs) { return protectedAbove(world, outputs, world.feet()); }

    public static BlockPos openColumn(WorldReader world, Outputs outputs) {
        BlockPos cell = stepOutCell(world, outputs);
        return cell == null ? world.feet() : cell;
    }

    public static boolean solidAbove(WorldReader world, Outputs outputs) {
        BlockPos feet = openColumn(world, outputs);
        for (int y = feet.getY() + HEAD_CELLS_ABOVE_FEET; y <= Math.min(world.terrainTopY(feet), world.topY() - 1); y++) {
            BlockPos pos = new BlockPos(feet.getX(), y, feet.getZ());
            if (!world.inBounds(pos) || !world.loaded(pos)) return false;
            if (full(world, pos) && !outputs.mining().protectedBlock(pos)) return true;
        }
        return false;
    }

    public static boolean coveredUpTo(WorldReader world, BlockPos column, int fromY, int toY) {
        for (int y = fromY; y <= toY; y++) {
            BlockPos pos = new BlockPos(column.getX(), y, column.getZ());
            if (!world.inBounds(pos) || !world.loaded(pos)) return false;
            if (full(world, pos) || world.state(pos).getFluidState().isIn(FluidTags.WATER)) return true;
        }
        return false;
    }

    public static BlockPos digOutCell(WorldReader world, Outputs outputs) {
        BlockPos feet = world.feet();
        BlockPos best = null;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            BlockPos cell = feet.add(dx, 0, dz);
            if ((dx == 0 && dz == 0) || !world.inBounds(cell.up()) || !world.loaded(cell) || !world.loaded(cell.up()) || !diggable(world, outputs, cell)
                || !diggable(world, outputs, cell.up()) || !world.state(cell.down()).isSolidBlock(world.client().world, cell.down())
                || protectedAbove(world, outputs, cell) != null) continue;
            if (best == null || cell.getSquaredDistance(feet) < best.getSquaredDistance(feet)) best = cell;
        }
        return best;
    }

    private static boolean diggable(WorldReader world, Outputs outputs, BlockPos pos) {
        var state = world.state(pos);
        if (state.isAir()) return true;
        return state.getFluidState().isEmpty() && world.hardness(pos) >= 0 && !outputs.mining().protectedBlock(pos);
    }

    public static BlockPos stepOutCell(WorldReader world, Outputs outputs) {
        return exitCell(world.feet(), cell -> exitable(world, outputs, cell) && standable(world, cell),
            cell -> exitable(world, outputs, cell) && wadeable(world, cell));
    }

    static BlockPos exitCell(BlockPos feet, Predicate<BlockPos> air, Predicate<BlockPos> water) {
        BlockPos dry = nearest(feet, air);
        return dry != null ? dry : nearest(feet, water);
    }

    private static BlockPos nearest(BlockPos feet, Predicate<BlockPos> valid) {
        BlockPos best = null;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            BlockPos cell = feet.add(dx, 0, dz);
            if ((dx == 0 && dz == 0) || !valid.test(cell)) continue;
            if (best == null || cell.getSquaredDistance(feet) < best.getSquaredDistance(feet)) best = cell;
        }
        return best;
    }

    private static boolean exitable(WorldReader world, Outputs outputs, BlockPos cell) {
        return world.inBounds(cell.up()) && world.loaded(cell) && world.loaded(cell.up()) && protectedAbove(world, outputs, cell) == null;
    }

    private static boolean wadeable(WorldReader world, BlockPos cell) {
        return world.state(cell).getFluidState().isIn(FluidTags.WATER) && (world.state(cell.up()).isAir() || world.state(cell.up()).getFluidState().isIn(FluidTags.WATER))
            && !full(world, cell) && !full(world, cell.up());
    }

    public static String medium(WorldReader world, BlockPos cell) { return world.state(cell).getFluidState().isIn(FluidTags.WATER) ? "water" : "air"; }

    private static boolean standable(WorldReader world, BlockPos cell) {
        return world.loaded(cell.down()) && world.state(cell).isAir() && world.state(cell.up()).isAir() && world.state(cell.down()).isSolidBlock(world.client().world, cell.down());
    }

    private static String protectedAbove(WorldReader world, Outputs outputs, BlockPos feet) {
        for (int y = feet.getY() + HEAD_CELLS_ABOVE_FEET; y <= Math.min(world.terrainTopY(feet), world.topY() - 1); y++) {
            BlockPos pos = new BlockPos(feet.getX(), y, feet.getZ());
            if (!world.inBounds(pos) || !world.loaded(pos)) return null;
            BlockState state = world.state(pos);
            if (state.isAir() || !state.getFluidState().isEmpty()) continue;
            if (outputs.mining().protectedBlock(pos)) return "protected-block-above type=" + Registries.BLOCK.getId(state.getBlock()) + " y=" + y;
        }
        return null;
    }
}
