package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.TickContext;
import net.minecraft.util.math.BlockPos;

final class HunterNativeTakeoff {
    private double takeoffPillarY;
    private BlockPos takeoffPlatform;
    private int takeoffAttempts;
    private boolean stuckPillared;
    private boolean takeoffStopped;

    void beginRetry(TickContext ctx) {
        takeoffPlatform = new BlockPos(ctx.sensors().feetX(), ctx.sensors().feetY() - 1, ctx.sensors().feetZ());
        takeoffPillarY = ctx.sensors().feetY() + HunterNativeCourse.takeoffPillarBlocks();
        takeoffAttempts++;
    }
    void noteAirborne() { takeoffAttempts = 0; }
    void stop() { takeoffStopped = true; }
    void resumeAfterPillar() { stuckPillared = true; takeoffAttempts = 0; }

    double takeoffPillarY() { return takeoffPillarY; }

    BlockPos takeoffPlatform() { return takeoffPlatform; }

    int takeoffAttempts() { return takeoffAttempts; }

    boolean stuckPillared() { return stuckPillared; }

    boolean takeoffStopped() { return takeoffStopped; }
}
