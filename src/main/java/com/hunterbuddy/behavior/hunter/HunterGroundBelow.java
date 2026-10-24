package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.mc.WorldReader;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;

final class HunterGroundBelow {
    private HunterGroundBelow() {}

    record Floor(BlockPos cell, boolean lava, boolean solid) {}

    static Floor scan(WorldReader world, BlockPos feet) {
        for (int y = feet.getY() - 1; y >= world.bottomY(); y--) {
            BlockPos probe = new BlockPos(feet.getX(), y, feet.getZ());
            if (!world.inBounds(probe) || !world.loaded(probe)) return null;
            var state = world.state(probe);
            if (!state.getFluidState().isEmpty()) return new Floor(probe, state.isOf(Blocks.LAVA) || state.getFluidState().isIn(FluidTags.LAVA), false);
            if (!state.isReplaceable()) return new Floor(probe, false, true);
        }
        return null;
    }

    static boolean safeToCut(WorldReader world, Sensors sensors) {
        Floor floor = scan(world, HunterDropPhysics.Motion.of(sensors).feet());
        return !sensors.inLava() && floor != null && floor.solid() && !floor.lava();
    }

    static boolean safeDuringFall(WorldReader world, Sensors sensors) {
        Floor floor = scan(world, HunterDropPhysics.Motion.of(sensors).feet());
        return !sensors.inLava() && floor != null && !floor.lava();
    }
}
