package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.nodes.progress.ProgressGuard;
import net.minecraft.util.math.BlockPos;

public final class HunterPortalWalkProgress {
    private static final double MIN_GAIN = 0.2;
    private static final int WINDOW_TICKS = 40;

    private HunterPortalWalkProgress() {}

    public static Node toward(BlockPos target, Node walk) {
        return new ProgressGuard(sensors -> -Math.hypot(sensors.x() - (target.getX() + 0.5), sensors.z() - (target.getZ() + 0.5)),
            MIN_GAIN, WINDOW_TICKS, walk);
    }
}
