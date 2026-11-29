package com.hunterbuddy.behavior.hunter.journal.alerts;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class HunterAnomalies {
    static final int MAX_ENTRIES = 32;
    static final long WINDOW_MS = 60_000L;
    static final long RENOTIFY_MS = 30L * 60_000L;
    static final long INCIDENT_QUIET_MS = 60_000L;

    private static final Map<String, HunterAnomaly> ENTRIES = new LinkedHashMap<>();
    private static long runs;

    private HunterAnomalies() {}

    public static synchronized long newRun() { return ++runs; }

    public static synchronized boolean note(String code, long run, HunterAnomaly.Level level, String summary, long nowMs, int threshold) {
        HunterAnomaly seen = record(code, run, level, summary, nowMs);
        boolean due = seen.count() >= threshold && seen.notifiable(nowMs, RENOTIFY_MS);
        keep(due ? seen.notified(nowMs) : seen);
        return due;
    }

    public static synchronized boolean event(String code, long run, HunterAnomaly.Level level, String summary, long nowMs) {
        keep(record(code, run, level, summary, nowMs).notified(nowMs));
        return true;
    }

    public static synchronized boolean incident(String code, long run, HunterAnomaly.Level level, String summary, long nowMs) {
        String text = HunterAlertText.clean(summary);
        HunterAnomaly previous = ENTRIES.remove(code);
        HunterAnomaly seen = previous == null ? HunterAnomaly.first(code, level, text, nowMs, run) : previous.refused(level, text, nowMs, INCIDENT_QUIET_MS, run);
        boolean opened = seen.count() == 1;
        keep(opened ? seen.notified(nowMs) : seen);
        return opened;
    }

    public static synchronized void recovered(String codeSuffix, long nowMs) {
        if (ENTRIES.isEmpty()) return;
        for (HunterAnomaly anomaly : new ArrayList<>(ENTRIES.values())) {
            if (anomaly.code().endsWith(codeSuffix) && anomaly.count() > 0) ENTRIES.put(anomaly.code(), anomaly.recovered(nowMs));
        }
    }

    public static synchronized List<HunterAnomaly> all() { return List.copyOf(ENTRIES.values()); }

    static synchronized void clear() {
        ENTRIES.clear();
        runs = 0;
    }

    private static HunterAnomaly record(String code, long run, HunterAnomaly.Level level, String summary, long nowMs) {
        String text = HunterAlertText.clean(summary);
        HunterAnomaly previous = ENTRIES.remove(code);
        return previous == null ? HunterAnomaly.first(code, level, text, nowMs, run) : previous.seen(level, text, nowMs, WINDOW_MS, run);
    }

    private static void keep(HunterAnomaly anomaly) {
        ENTRIES.put(anomaly.code(), anomaly);
        while (ENTRIES.size() > MAX_ENTRIES) {
            Iterator<String> eldest = ENTRIES.keySet().iterator();
            eldest.next();
            eldest.remove();
        }
    }
}
