package com.hunterbuddy.modules.waypointfollow;

import meteordevelopment.meteorclient.MeteorClient;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;

public final class LavaEscapeTerrain {
    private LavaEscapeTerrain() {
    }

    public static Direction directionToward(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        if (Math.abs(dx) >= Math.abs(dz)) return dx >= 0 ? Direction.EAST : Direction.WEST;
        return dz >= 0 ? Direction.SOUTH : Direction.NORTH;
    }

    public static boolean isOpen(BlockPos pos) {
        BlockState state = MeteorClient.mc.level.getBlockState(pos);
        return !state.getFluidState().is(FluidTags.LAVA)
            && state.getCollisionShape(MeteorClient.mc.level, pos).isEmpty();
    }

    public static boolean isBreakable(BlockPos pos) {
        BlockState state = MeteorClient.mc.level.getBlockState(pos);
        return state.getFluidState().isEmpty()
            && !state.getCollisionShape(MeteorClient.mc.level, pos).isEmpty()
            && state.getDestroySpeed(MeteorClient.mc.level, pos) >= 0.0F;
    }
}
