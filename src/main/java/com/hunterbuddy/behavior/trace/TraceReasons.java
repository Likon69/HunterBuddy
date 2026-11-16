package com.hunterbuddy.behavior.trace;

public final class TraceReasons {
    public static final String TRANSACTION_CONFIRMED = "TRANSACTION_CONFIRMED";
    public static final String SAFE_IDLE = "safe idle";
    public static final String ENTER = "enter";
    public static final String RECONNECTED = "reconnected";
    public static final String RESTART = "restart";
    public static final String RESTART_WAIT = "restart-wait";
    public static final String STARTED = "started";
    public static final String SWITCHED = "switched";
    public static final String REFUSED = "refused";
    public static final String PAUSED = "paused";
    public static final String RESUMED = "resumed";
    public static final String OVERDUE = "overdue";
    public static final String STOPPED = "STOPPED";
    public static final String DISCONNECTED = "DISCONNECTED";
    public static final String DEAD = "DEAD";
    public static final String WORLD_CHANGED = "WORLD_CHANGED";
    public static final String FAULT = "FAULT";

    private TraceReasons() {}
}
