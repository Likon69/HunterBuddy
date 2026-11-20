package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import net.minecraft.util.math.BlockPos;

public record HunterSurveyRun(HunterDimension dimension, double startX, double startZ, double heading, int round, int maxBlocks) {
    boolean valid() {
        return dimension != null && Double.isFinite(startX) && Double.isFinite(startZ) && Double.isFinite(heading) && round >= 0 && maxBlocks > 0;
    }

    BlockPos end(int y) {
        return BlockPos.ofFloored(startX + Math.cos(heading) * maxBlocks, y, startZ + Math.sin(heading) * maxBlocks);
    }

    boolean exhausted(double x, double z) { return Math.hypot(x - startX, z - startZ) >= maxBlocks; }
}
