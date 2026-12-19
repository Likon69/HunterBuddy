package com.hunterbuddy.behavior.hunter.flight.lava;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TargetPoint;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalSite;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;

final class HunterLavaTerrain {
    private static final int LAVA_RISE_LIMIT = 3;

    private HunterLavaTerrain() {}

    static BlockPos feet(Sensors sensors) { return new BlockPos(sensors.feetX(), sensors.feetY(), sensors.feetZ()); }

    static boolean lava(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && world.state(pos).getFluidState().is(FluidTags.LAVA);
    }

    static boolean headInLava(WorldReader world) {
        TargetPoint eyes = world.eyes();
        return lava(world, BlockPos.containing(eyes.x(), eyes.y(), eyes.z()));
    }

    static int lavaAboveHead(WorldReader world, int limit) {
        TargetPoint eyes = world.eyes();
        BlockPos probe = BlockPos.containing(eyes.x(), eyes.y(), eyes.z());
        int count = 0;
        while (count < limit && lava(world, probe.above(count))) count++;
        return count;
    }

    static boolean obsidianBesideLava(WorldReader world, BlockPos block) {
        if (!world.inBounds(block) || !world.loaded(block) || !world.state(block).is(Blocks.OBSIDIAN)) return false;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos beside = block.relative(direction);
            if (lava(world, beside) || lava(world, beside.below())) return true;
        }
        return false;
    }

    static boolean replaceable(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && world.state(pos).canBeReplaced();
    }

    static boolean airAbove(WorldReader world, BlockPos pos) {
        return HunterPortalSite.air(world, pos.above()) && HunterPortalSite.air(world, pos.above(2));
    }

    static boolean twoAirCellsAtFeet(WorldReader world, Sensors sensors) {
        BlockPos feet = feet(sensors);
        return HunterPortalSite.air(world, feet) && HunterPortalSite.air(world, feet.above());
    }

    private static BlockPos lavaTop(WorldReader world, BlockPos cell) {
        BlockPos top = cell;
        for (int i = 0; i < LAVA_RISE_LIMIT && lava(world, top.above()); i++) top = top.above();
        return top;
    }

    static boolean surfaceBlockStands(WorldReader world, Sensors sensors) {
        BlockPos cell = surfaceCell(world, sensors);
        return cell != null && full(world, cell);
    }

    private static boolean full(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && !world.state(pos).canBeReplaced();
    }

    static BlockPos surfaceCell(WorldReader world, Sensors sensors) {
        BlockPos feet = feet(sensors);
        BlockPos level = sensors.onGround() ? feet.below() : feet;
        BlockPos fallback = null;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos placed = lavaTop(world, level.relative(direction));
            if (full(world, placed) && airAbove(world, placed)) return placed;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos cell = lavaTop(world, level.relative(direction));
            if (!replaceable(world, cell)) continue;
            if (airAbove(world, cell)) return cell;
            if (fallback == null) fallback = cell;
        }
        return fallback;
    }
}
