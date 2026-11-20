package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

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
        BlockPos base = seed.offset(along.getOpposite(), left).down(down);
        for (int x = 0; x < width; x++) for (int y = 0; y < height; y++) {
            if (!HunterPortalSite.air(world, base.offset(along, x).up(y))) return null;
        }
        int obsidian = 0;
        for (int x = 0; x < width; x++) {
            if (HunterPortalShape.obsidian(world, base.offset(along, x).down())) obsidian++;
            if (HunterPortalShape.obsidian(world, base.offset(along, x).up(height))) obsidian++;
        }
        for (int y = 0; y < height; y++) {
            if (HunterPortalShape.obsidian(world, base.offset(along, -1).up(y))) obsidian++;
            if (HunterPortalShape.obsidian(world, base.offset(along, width).up(y))) obsidian++;
        }
        if (obsidian < MIN_OBSIDIAN) return null;
        int corners = 0;
        for (int x : new int[] {-1, width}) for (int y : new int[] {-1, height}) {
            if (HunterPortalShape.obsidian(world, base.offset(along, x).up(y))) corners++;
        }
        return new HunterFrameShape(base.toImmutable(), along, width, height, corners, obsidian);
    }

    private static int reach(WorldReader world, BlockPos from, Direction direction) {
        for (int steps = 1; steps <= MAX_SPAN; steps++) {
            BlockPos pos = from.offset(direction, steps);
            if (HunterPortalShape.obsidian(world, pos)) return steps - 1;
            if (!HunterPortalSite.air(world, pos)) return -1;
        }
        return -1;
    }
}
