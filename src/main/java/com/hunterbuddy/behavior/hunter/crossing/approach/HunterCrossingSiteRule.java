package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import net.minecraft.util.math.BlockPos;

public final class HunterCrossingSiteRule {
    private HunterCrossingSiteRule() {}

    public static boolean nearTarget(HunterCheckContext check, double x, double z) {
        BlockPos target = check.aim().target();
        return target != null && Math.hypot(target.getX() + 0.5 - x, target.getZ() + 0.5 - z)
            <= check.route().settings().decimal("native-arrival-distance");
    }

    public static boolean onTrail(HunterCheckContext check, int x, int z) {
        HunterGrid grid = check.route().runtime().regions().grid(check.originDimension());
        return check.inPlace() || check.route().navigation().trailChunks().era(grid, check.originDimension(), x >> 4, z >> 4).trail();
    }
}
