package com.hunterbuddy.behavior.hunter.journal.run;

import com.hunterbuddy.behavior.core.runtime.Clock;
import java.util.function.LongSupplier;

public final class HunterRunTime {
    public record Shares(long realMs, long workMs, long pauseMs, long waitMs, long freezeMs) {}

    private static final long NANOS_PER_MILLI = 1_000_000L;
    private static final long NO_PAUSE = -1L;

    static volatile LongSupplier time = () -> System.nanoTime() / NANOS_PER_MILLI;

    private static Clock clock;
    private static long startedMs;
    private static long startActiveMs;
    private static long startFrozenMs;
    private static long pausedMs;
    private static long pausedSince = NO_PAUSE;

    private HunterRunTime() {}

    public static synchronized void begin(Clock runClock) {
        clock = runClock;
        startedMs = time.getAsLong();
        startActiveMs = runClock.activeMs();
        startFrozenMs = runClock.frozenMs();
        pausedMs = 0L;
        pausedSince = NO_PAUSE;
    }

    public static synchronized void pauseBegan() {
        if (clock != null && pausedSince == NO_PAUSE) pausedSince = time.getAsLong();
    }

    public static synchronized void pauseEnded() {
        if (pausedSince == NO_PAUSE) return;
        pausedMs += time.getAsLong() - pausedSince;
        pausedSince = NO_PAUSE;
    }

    public static synchronized Shares finish() {
        if (clock == null) return new Shares(0L, 0L, 0L, 0L, 0L);
        pauseEnded();
        long real = time.getAsLong() - startedMs;
        long work = clock.activeMs() - startActiveMs;
        long freeze = clock.frozenMs() - startFrozenMs;
        Shares shares = new Shares(real, work, pausedMs, Math.max(0L, real - work - freeze - pausedMs), freeze);
        clock = null;
        return shares;
    }
}
