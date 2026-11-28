package com.hunterbuddy.behavior.hunter.flight.lava;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TargetPoint;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalSite;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

final class HunterLavaTerrain {
    private static final int LAVA_RISE_LIMIT = 3;

    private HunterLavaTerrain() {}

    static BlockPos feet(Sensors sensors) { return new BlockPos(sensors.feetX(), sensors.feetY(), sensors.feetZ()); }

    static boolean lava(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && world.state(pos).getFluidState().isIn(FluidTags.LAVA);
    }

    static boolean headInLava(WorldReader world) {
        TargetPoint eyes = world.eyes();
        return lava(world, BlockPos.ofFloored(eyes.x(), eyes.y(), eyes.z()));
    }

    static int lavaAboveHead(WorldReader world, int limit) {
        TargetPoint eyes = world.eyes();
        BlockPos probe = BlockPos.ofFloored(eyes.x(), eyes.y(), eyes.z());
        int count = 0;
        while (count < limit && lava(world, probe.up(count))) count++;
        return count;
    }

    static boolean obsidianBesideLava(WorldReader world, BlockPos block) {
        if (!world.inBounds(block) || !world.loaded(block) || !world.state(block).isOf(Blocks.OBSIDIAN)) return false;
        for (Direction direction : Direction.Type.HORIZONTAL) {
            BlockPos beside = block.offset(direction);
            if (lava(world, beside) || lava(world, beside.down())) return true;
        }
        return false;
    }

    static boolean replaceable(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && world.state(pos).isReplaceable();
    }

    static boolean airAbove(WorldReader world, BlockPos pos) {
        return HunterPortalSite.air(world, pos.up()) && HunterPortalSite.air(world, pos.up(2));
    }

    static boolean twoAirCellsAtFeet(WorldReader world, Sensors sensors) {
        BlockPos feet = feet(sensors);
        return HunterPortalSite.air(world, feet) && HunterPortalSite.air(world, feet.up());
    }

    private static BlockPos lavaTop(WorldReader world, BlockPos cell) {
        BlockPos top = cell;
        for (int i = 0; i < LAVA_RISE_LIMIT && lava(world, top.up()); i++) top = top.up();
        return top;
    }

    static boolean surfaceBlockStands(WorldReader world, Sensors sensors) {
        BlockPos cell = surfaceCell(world, sensors);
        return cell != null && full(world, cell);
    }

    private static boolean full(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && !world.state(pos).isReplaceable();
    }

    static BlockPos surfaceCell(WorldReader world, Sensors sensors) {
        BlockPos feet = feet(sensors);
        BlockPos level = sensors.onGround() ? feet.down() : feet;
        BlockPos fallback = null;
        for (Direction direction : Direction.Type.HORIZONTAL) {
            BlockPos placed = lavaTop(world, level.offset(direction));
            if (full(world, placed) && airAbove(world, placed)) return placed;
        }
        for (Direction direction : Direction.Type.HORIZONTAL) {
            BlockPos cell = lavaTop(world, level.offset(direction));
            if (!replaceable(world, cell)) continue;
            if (airAbove(world, cell)) return cell;
            if (fallback == null) fallback = cell;
        }
        return fallback;
    }
}
