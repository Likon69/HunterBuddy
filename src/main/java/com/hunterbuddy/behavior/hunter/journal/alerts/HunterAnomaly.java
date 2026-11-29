package com.hunterbuddy.behavior.hunter.journal.alerts;

public record HunterAnomaly(String code, Level level, String summary, long firstAtMs, long lastAtMs, int count, long notifiedAtMs, long run, long notifiedRun) {
    public static final long NEVER = -1L;

    public enum Level { NOTICE, WARNING, STOP }

    static HunterAnomaly first(String code, Level level, String summary, long nowMs, long run) {
        return new HunterAnomaly(code, level, summary, nowMs, nowMs, 1, NEVER, run, 0L);
    }

    HunterAnomaly seen(Level next, String text, long nowMs, long windowMs, long currentRun) {
        boolean fresh = currentRun != run || nowMs - firstAtMs > windowMs;
        return new HunterAnomaly(code, next, text, fresh ? nowMs : firstAtMs, nowMs, fresh ? 1 : count + 1, notifiedAtMs, currentRun, notifiedRun);
    }

    HunterAnomaly refused(Level next, String text, long nowMs, long quietMs, long currentRun) {
        boolean fresh = currentRun != run || count == 0 || nowMs - lastAtMs > quietMs;
        return new HunterAnomaly(code, next, text, fresh ? nowMs : firstAtMs, nowMs, fresh ? 1 : count + 1, fresh ? NEVER : notifiedAtMs, currentRun, fresh ? 0L : notifiedRun);
    }

    HunterAnomaly notified(long nowMs) {
        return new HunterAnomaly(code, level, summary, firstAtMs, lastAtMs, count, nowMs, run, run);
    }

    HunterAnomaly recovered(long nowMs) {
        return new HunterAnomaly(code, level, summary, nowMs, lastAtMs, 0, notifiedAtMs, run, notifiedRun);
    }

    boolean notifiable(long nowMs, long quietMs) {
        return notifiedAtMs == NEVER || notifiedRun != run || nowMs - notifiedAtMs >= quietMs;
    }
}
