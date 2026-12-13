package com.hunterbuddy.behavior.hunter.route.resume;

import java.util.function.LongSupplier;

public final class HunterResumeOutcome {
    public enum Mode { NONE, RECOVER, STOP, ABANDONED, AREA_REFUSED }

    static final long GIVE_UP_MS = 60_000L;
    private static final long NANOS_PER_MILLI = 1_000_000L;
    private static final long NEVER = Long.MIN_VALUE;

    static volatile LongSupplier time = () -> System.nanoTime() / NANOS_PER_MILLI;

    private static Mode mode = Mode.NONE;
    private static String reason = "";
    private static long failingSince = NEVER;
    private static Mode origin = Mode.NONE;
    private static String originReason = "";

    private HunterResumeOutcome() {}

    public static synchronized void requestRecover(String why) { begin(Mode.RECOVER, why); }

    public static synchronized void requestStop(String why) { begin(Mode.STOP, why); }

    public static synchronized void refuseArea(String why) { begin(Mode.AREA_REFUSED, why); }

    public static synchronized Mode mode() { return mode; }

    public static synchronized boolean active() { return mode != Mode.NONE; }

    public static synchronized boolean is(Mode wanted) { return mode == wanted; }

    public static synchronized String reason() { return reason; }

    public static synchronized boolean noteLandingFailure(boolean supported) {
        long now = time.getAsLong();
        if (failingSince == NEVER) failingSince = now;
        if (mode == Mode.ABANDONED || mode == Mode.NONE || now - failingSince < GIVE_UP_MS || !supported) return false;
        origin = mode;
        originReason = reason;
        reason = "landing impossible for " + GIVE_UP_MS / 1_000L + " seconds: " + reason;
        mode = Mode.ABANDONED;
        return true;
    }

    public static synchronized boolean resumeLanding() {
        if (mode != Mode.ABANDONED) return false;
        mode = origin;
        reason = originReason;
        failingSince = NEVER;
        return true;
    }

    public static synchronized void completeRecovery() { clear(); }

    public static synchronized void clear() {
        mode = Mode.NONE;
        reason = "";
        failingSince = NEVER;
        origin = Mode.NONE;
        originReason = "";
    }

    private static void begin(Mode wanted, String why) {
        mode = wanted;
        reason = why;
        failingSince = NEVER;
    }
}
