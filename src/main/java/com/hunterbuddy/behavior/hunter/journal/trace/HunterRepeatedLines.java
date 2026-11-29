package com.hunterbuddy.behavior.hunter.journal.trace;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

public final class HunterRepeatedLines {
    public static final long WINDOW_MS = 60_000;
    private static final int DEFAULT_KEYS = 256;
    private static final int KEY_TEXT = 160;
    private static final String PREFIX = "HunterBot ";
    private static final Set<String> TOKENS = Set.of("STAGE_FAILED", "SERVER_SETBACK", "SIGNAL_STOP_REFUSED", "FRAME_WAIT", "PORTAL_INSIDE",
        "BT_FAILURE", "BT_RECOVERY", "BT_GATE", "BT_HOOK");
    private static final Pattern IDENTIFIER = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern NUMBER = Pattern.compile("-?\\d+(?:\\.\\d+)?");

    public record Verdict(boolean write, List<String> summaries) {}

    private static final class Entry {
        final String token;
        final String text;
        long windowStart;
        int suppressed;

        Entry(String token, String text, long windowStart) {
            this.token = token;
            this.text = text;
            this.windowStart = windowStart;
        }
    }

    private final LongSupplier clockMs;
    private final int maxKeys;
    private final Map<String, Entry> entries = new LinkedHashMap<>();

    public HunterRepeatedLines(LongSupplier clockMs) { this(clockMs, DEFAULT_KEYS); }

    public HunterRepeatedLines(LongSupplier clockMs, int maxKeys) {
        this.clockMs = clockMs;
        this.maxKeys = maxKeys;
    }

    public synchronized Verdict admit(String line) {
        long now = clockMs.getAsLong();
        List<String> summaries = flushElapsed(now);
        String token = tokenOf(line);
        if (token == null || !TOKENS.contains(token)) return new Verdict(true, summaries);
        String text = normalise(line.substring(PREFIX.length() + token.length()));
        String key = token + text;
        Entry entry = entries.get(key);
        if (entry == null) {
            if (entries.size() >= maxKeys) {
                Iterator<Entry> oldest = entries.values().iterator();
                Entry evicted = oldest.next();
                if (evicted.suppressed > 0) summaries.add(summary(evicted, now));
                oldest.remove();
            }
            entries.put(key, new Entry(token, text, now));
            return new Verdict(true, summaries);
        }
        entry.suppressed++;
        return new Verdict(false, summaries);
    }

    public synchronized List<String> flush() {
        long now = clockMs.getAsLong();
        List<String> summaries = new ArrayList<>();
        for (Entry entry : entries.values()) if (entry.suppressed > 0) summaries.add(summary(entry, now));
        entries.clear();
        return summaries;
    }

    private static String summary(Entry entry, long now) {
        return PREFIX + "REPEATED_" + entry.token + " count=" + entry.suppressed + " windowMs=" + (now - entry.windowStart)
            + " key=" + (entry.text.length() > KEY_TEXT ? entry.text.substring(0, KEY_TEXT) : entry.text);
    }

    private List<String> flushElapsed(long now) {
        List<String> summaries = new ArrayList<>();
        for (Iterator<Entry> each = entries.values().iterator(); each.hasNext();) {
            Entry entry = each.next();
            if (now - entry.windowStart < WINDOW_MS) continue;
            if (entry.suppressed > 0) summaries.add(summary(entry, now));
            each.remove();
        }
        return summaries;
    }

    static boolean repeatable(String line) {
        String token = tokenOf(line);
        return token != null && TOKENS.contains(token);
    }

    static String normalise(String text) {
        return NUMBER.matcher(IDENTIFIER.matcher(text).replaceAll("#")).replaceAll("#").trim();
    }

    static String tokenOf(String line) {
        if (!line.startsWith(PREFIX)) return null;
        int end = line.indexOf(' ', PREFIX.length());
        return end < 0 ? line.substring(PREFIX.length()) : line.substring(PREFIX.length(), end);
    }
}
