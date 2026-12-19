package com.hunterbuddy.behavior.mc.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.FallingBlock;

public final class MineGeometry {
    private MineGeometry() {}

    public static boolean clear(WorldReader world, BlockPos point) {
        if (!world.inBounds(point) || !world.loaded(point)) return false;
        return world.state(point).isAir() || world.state(point).getFluidState().is(FluidTags.WATER) && world.cleared(point);
    }

    public static boolean floor(WorldReader world, BlockPos point) {
        if (!world.inBounds(point) || !world.loaded(point)) return false;
        if (!world.state(point).isFaceSturdy(world.client().level, point, Direction.UP)) return false;
        BlockPos below = point;
        while (world.state(below).getBlock() instanceof FallingBlock) {
            below = below.below();
            if (!world.inBounds(below) || !world.loaded(below)
                || !world.state(below).isFaceSturdy(world.client().level, below, Direction.UP)) return false;
        }
        return true;
    }

    public static boolean standing(WorldReader world, BlockPos feet) {
        return clear(world, feet) && clear(world, feet.above()) && floor(world, feet.below());
    }

    public static boolean swimmable(WorldReader world, BlockPos feet) {
        return clear(world, feet) && clear(world, feet.above())
            && (world.state(feet).getFluidState().is(FluidTags.WATER) || world.state(feet.above()).getFluidState().is(FluidTags.WATER));
    }

    public static boolean lavaAdjacent(WorldReader world, BlockPos point) {
        if (world.loaded(point) && world.state(point).getFluidState().is(FluidTags.LAVA)) return true;
        for (Direction direction : Direction.values()) {
            BlockPos neighbor = point.relative(direction);
            if (world.loaded(neighbor) && world.state(neighbor).getFluidState().is(FluidTags.LAVA)) return true;
        }
        return false;
    }

    public static boolean fallingAbove(WorldReader world, BlockPos point) {
        BlockPos above = point.above();
        return !world.loaded(above) || world.state(above).getBlock() instanceof FallingBlock;
    }
}
