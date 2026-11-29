package com.hunterbuddy.behavior.hunter.route.resume;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.LongSupplier;

public final class HunterResumeLedger {
    private static final long NANOS_PER_MILLI = 1_000_000L;
    private static final long WINDOW_MS = 3_600_000L;

    static volatile LongSupplier time = () -> System.nanoTime() / NANOS_PER_MILLI;

    private static final Deque<Long> RESUMES = new ArrayDeque<>();

    private HunterResumeLedger() {}

    public static synchronized int lastHour() {
        expire();
        return RESUMES.size();
    }

    public static synchronized void record() {
        expire();
        RESUMES.addLast(time.getAsLong());
    }

    static synchronized void clear() { RESUMES.clear(); }

    private static void expire() {
        long now = time.getAsLong();
        while (!RESUMES.isEmpty() && now - RESUMES.peekFirst() >= WINDOW_MS) RESUMES.removeFirst();
    }
}
