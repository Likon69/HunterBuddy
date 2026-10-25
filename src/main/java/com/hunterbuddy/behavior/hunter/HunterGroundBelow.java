package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.mc.WorldReader;
import java.util.OptionalDouble;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;

final class HunterGroundBelow {
    private static final int LAVA_SCAN_FROM = -4;
    private static final int LAVA_SCAN_TO = -1;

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

    static boolean dryFloorUnderfoot(WorldReader world) {
        BlockPos feet = world.feet();
        Floor floor = scan(world, feet);
        return floor != null && floor.solid() && floor.cell().equals(feet.down()) && !HunterRegearBox.lavaNear(world, feet, LAVA_SCAN_FROM, LAVA_SCAN_TO);
    }

    static boolean safeToCut(WorldReader world, Sensors sensors, int lavaMargin) {
        Floor floor = scan(world, HunterDropPhysics.Motion.of(sensors).feet());
        return clearOfLava(sensors, floor, lavaMargin) && (floor.lava() || floor.solid());
    }

    static boolean safeDuringFall(WorldReader world, Sensors sensors, int lavaMargin) {
        return clearOfLava(sensors, scan(world, HunterDropPhysics.Motion.of(sensors).feet()), lavaMargin);
    }

    private static boolean clearOfLava(Sensors sensors, Floor floor, int lavaMargin) {
        if (sensors.inLava() || floor == null) return false;
        return !floor.lava() || HunterDropPhysics.predict(sensors).cell().getY() >= floor.cell().getY() + 1 + lavaMargin;
    }

    static OptionalDouble lavaGap(WorldReader world, Sensors sensors) {
        Floor floor = scan(world, HunterDropPhysics.Motion.of(sensors).feet());
        return floor != null && floor.lava() ? OptionalDouble.of(sensors.y() - floor.cell().getY() - 1) : OptionalDouble.empty();
    }
}
