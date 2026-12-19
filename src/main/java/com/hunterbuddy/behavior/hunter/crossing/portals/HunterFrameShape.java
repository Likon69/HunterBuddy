package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

public record HunterFrameShape(BlockPos base, Direction along, int width, int height, int corners, int obsidian) {
    private static final int MIN_OBSIDIAN = 6;
    private static final int MAX_SPAN = 21;

    public static HunterFrameShape read(WorldReader world, BlockPos seed, Direction along) {
        if (!HunterPortalSite.air(world, seed)) return null;
        int left = reach(world, seed, along.getOpposite());
        int right = reach(world, seed, along);
        int down = reach(world, seed, Direction.DOWN);
        int up = reach(world, seed, Direction.UP);
        if (left < 0 || right < 0 || down < 0 || up < 0) return null;
        int width = left + right + 1;
        int height = down + up + 1;
        if (width < 2 || width > MAX_SPAN || height < 3 || height > MAX_SPAN) return null;
        BlockPos base = seed.relative(along.getOpposite(), left).below(down);
        for (int x = 0; x < width; x++) for (int y = 0; y < height; y++) {
            if (!HunterPortalSite.air(world, base.relative(along, x).above(y))) return null;
        }
        int obsidian = 0;
        for (int x = 0; x < width; x++) {
            if (HunterPortalShape.obsidian(world, base.relative(along, x).below())) obsidian++;
            if (HunterPortalShape.obsidian(world, base.relative(along, x).above(height))) obsidian++;
        }
        for (int y = 0; y < height; y++) {
            if (HunterPortalShape.obsidian(world, base.relative(along, -1).above(y))) obsidian++;
            if (HunterPortalShape.obsidian(world, base.relative(along, width).above(y))) obsidian++;
        }
        if (obsidian < MIN_OBSIDIAN) return null;
        int corners = 0;
        for (int x : new int[] {-1, width}) for (int y : new int[] {-1, height}) {
            if (HunterPortalShape.obsidian(world, base.relative(along, x).above(y))) corners++;
        }
        return new HunterFrameShape(base.immutable(), along, width, height, corners, obsidian);
    }

    private static int reach(WorldReader world, BlockPos from, Direction direction) {
        for (int steps = 1; steps <= MAX_SPAN; steps++) {
            BlockPos pos = from.relative(direction, steps);
            if (HunterPortalShape.obsidian(world, pos)) return steps - 1;
            if (!HunterPortalSite.air(world, pos)) return -1;
        }
        return -1;
    }
}
