package com.hunterbuddy.behavior.hunter.journal.trace;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class HunterTickClock {
    private static final long MILLIS_PER_TICK = 50;
    private static final long NANOS_PER_MILLI = 1_000_000;
    private static final Map<String, Long> STAGES = new LinkedHashMap<>();
    private static long started;
    private static long marked;
    private static volatile long beganAt = System.nanoTime();
    private static volatile boolean expected;

    private HunterTickClock() {}

    public static void begin() {
        STAGES.clear();
        started = System.nanoTime();
        beganAt = started;
        marked = started;
    }

    public static void expect(boolean value) { expected = value; }

    public static boolean expected() { return expected; }

    public static long millisSinceTick() { return (System.nanoTime() - beganAt) / NANOS_PER_MILLI; }

    public static void stage(String name) {
        long now = System.nanoTime();
        STAGES.merge(name, now - marked, Long::sum);
        marked = now;
    }

    public static String slow() {
        stage("engine-rest");
        long total = (marked - started) / NANOS_PER_MILLI;
        if (total < MILLIS_PER_TICK) return null;
        StringBuilder line = new StringBuilder("HunterBot HUNTER_TICK_SLOW total=" + total + "ms");
        STAGES.forEach((name, nanos) -> {
            if (nanos >= NANOS_PER_MILLI) line.append(' ').append(name).append('=').append(String.format(Locale.ROOT, "%.1f", nanos / 1e6)).append("ms");
        });
        return line.toString();
    }
}
