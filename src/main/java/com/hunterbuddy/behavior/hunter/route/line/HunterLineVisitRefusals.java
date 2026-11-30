package com.hunterbuddy.behavior.hunter.route.line;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class HunterLineVisitRefusals {
    public record Refusal(long cell, String reason, long atMs) {}

    private static final Map<String, Refusal> LAST = new ConcurrentHashMap<>();

    private HunterLineVisitRefusals() {}

    public static void refuse(String server, long cell, String reason, long nowMs) { LAST.put(String.valueOf(server), new Refusal(cell, reason, nowMs)); }

    public static Refusal recent(String server, long nowMs, long windowMs) {
        Refusal refusal = LAST.get(String.valueOf(server));
        return refusal != null && nowMs - refusal.atMs() <= windowMs ? refusal : null;
    }
}
