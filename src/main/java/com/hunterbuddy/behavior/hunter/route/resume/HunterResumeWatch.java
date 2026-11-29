package com.hunterbuddy.behavior.hunter.route.resume;

import java.util.function.LongSupplier;

public final class HunterResumeWatch {
    private static final long NANOS_PER_MILLI = 1_000_000L;
    private static final long NEVER = Long.MIN_VALUE;

    static volatile LongSupplier time = () -> System.nanoTime() / NANOS_PER_MILLI;

    private static volatile long lastAliveMs = NEVER;

    private HunterResumeWatch() {}

    public static void alive() { lastAliveMs = time.getAsLong(); }

    public static void forget() { lastAliveMs = NEVER; }

    public static long interruptionMs() {
        long last = lastAliveMs;
        return last == NEVER ? 0L : Math.max(0L, time.getAsLong() - last);
    }
}
