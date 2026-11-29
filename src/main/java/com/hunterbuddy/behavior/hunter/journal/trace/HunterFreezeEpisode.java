package com.hunterbuddy.behavior.hunter.journal.trace;

import java.util.function.Supplier;

final class HunterFreezeEpisode {
    enum Report { NONE, FULL_STACK, CONTINUES, END }

    static final long STALL_MILLIS = 2000;
    static final long REPEAT_MILLIS = 5000;
    private boolean active;
    private long lastReportAt;
    private long longest;
    private String reportedTop = "";

    Report step(long stalledMillis, long nowMillis, Supplier<String> topFrame) {
        if (stalledMillis < STALL_MILLIS) {
            if (!active) return Report.NONE;
            active = false;
            return Report.END;
        }
        longest = Math.max(longest, stalledMillis);
        if (!active) {
            active = true;
            lastReportAt = nowMillis;
            reportedTop = topFrame.get();
            return Report.FULL_STACK;
        }
        if (nowMillis - lastReportAt < REPEAT_MILLIS) return Report.NONE;
        lastReportAt = nowMillis;
        String top = topFrame.get();
        if (top.equals(reportedTop)) return Report.CONTINUES;
        reportedTop = top;
        return Report.FULL_STACK;
    }

    long longest() { return longest; }
}
