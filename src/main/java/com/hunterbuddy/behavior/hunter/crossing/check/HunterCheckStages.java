package com.hunterbuddy.behavior.hunter.crossing.check;

import java.util.HashMap;
import java.util.Map;

public final class HunterCheckStages {
    private static final String CANDIDATE = "Candidate";
    private final Map<String, Long> durations = new HashMap<>();
    private String current = CANDIDATE;
    private long since;

    HunterCheckStages(long now) { since = now; }

    public String current() { return current; }

    boolean started() { return !current.equals(CANDIDATE); }

    void enter(String next, long now) {
        close(now);
        current = next;
        since = now;
    }

    void close(long now) {
        durations.merge(current, Math.max(0, now - since), Long::sum);
        since = now;
    }

    Map<String, Long> durationsAt(long now) {
        Map<String, Long> total = new HashMap<>(durations);
        total.merge(current, Math.max(0, now - since), Long::sum);
        return total;
    }
}
