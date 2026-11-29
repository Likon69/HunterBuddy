package com.hunterbuddy.behavior.hunter.flight.recovery;

public final class HunterRedeployReserve {
    public static final int REDEPLOY_TICKS = 15;
    public static final double SPEED_GAIN = 0.8;
    public static final int PULL_OUT_BLOCKS = 10;

    private HunterRedeployReserve() {}

    public static double blocks(double verticalSpeed) { return Math.ceil(REDEPLOY_TICKS * (Math.abs(verticalSpeed) + SPEED_GAIN)) + PULL_OUT_BLOCKS; }
}
