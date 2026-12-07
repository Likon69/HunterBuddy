package com.hunterbuddy.behavior.hunter.flight.travel;

import net.minecraft.util.math.BlockPos;

public final class HunterNativeCommand {
    private BlockPos commanded;
    private double commandedHeading;
    private String pendingReason;
    private int pendingTicks;

    void aim(BlockPos desired, double heading) {
        commanded = desired.toImmutable();
        commandedHeading = heading;
        pendingReason = "INITIAL";
    }
    void retarget(BlockPos desired, double heading, String reason) {
        commanded = desired.toImmutable();
        commandedHeading = heading;
        pendingReason = reason;
        pendingTicks = 0;
    }
    int advancePendingTick() { return pendingTicks++; }
    void confirmCommand() { pendingReason = null; pendingTicks = 0; }

    public BlockPos commanded() { return commanded; }

    public double commandedHeading() { return commandedHeading; }

    String pendingReason() { return pendingReason; }
}
