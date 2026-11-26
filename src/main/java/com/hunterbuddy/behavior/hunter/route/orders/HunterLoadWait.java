package com.hunterbuddy.behavior.hunter.route.orders;

public final class HunterLoadWait {
    public static final int REGION_WAIT_TICKS = 200;

    private HunterLoadWait() {}

    public static boolean waiting(boolean resident, int waitedTicks) { return !resident && waitedTicks <= REGION_WAIT_TICKS; }
}
