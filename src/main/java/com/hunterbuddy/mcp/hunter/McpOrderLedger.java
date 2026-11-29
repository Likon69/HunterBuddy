package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.Objects;

public final class McpOrderLedger {
    private static final int KEPT = 16;
    private static final String NOTE_SOURCE = "HunterMapOrders.lastNote";
    private static final String TEXT_SOURCE = "HunterMapOrders.last";

    private static final class Entry {
        final String id;
        final String kind;
        final long cursor;
        final long placedAt;
        final boolean tracked;
        String seenState;
        String seenReason;
        String seenText;
        String state;
        String reason;
        String text;
        long noteAt;
        long textAt;

        Entry(String id, String kind, long cursor, long placedAt, boolean tracked, String state, String reason, String text) {
            this.id = id;
            this.kind = kind;
            this.cursor = cursor;
            this.placedAt = placedAt;
            this.tracked = tracked;
            this.seenState = state;
            this.seenReason = reason;
            this.seenText = text;
        }
    }

    private final ArrayDeque<Entry> entries = new ArrayDeque<>();
    private long counter;

    public synchronized String record(String kind, long cursor, boolean tracked, String baselineState, String baselineReason, String baselineText, long now) {
        if (entries.size() == KEPT) entries.removeFirst();
        String id = "o" + (++counter);
        entries.addLast(new Entry(id, kind, cursor, now, tracked, baselineState, baselineReason, baselineText));
        return id;
    }

    public synchronized void observe(String state, String reason, String text, long now) {
        Entry latest = entries.peekLast();
        if (latest == null || !latest.tracked) return;
        boolean noteChanged = state != null && !(Objects.equals(state, latest.seenState) && Objects.equals(reason, latest.seenReason));
        boolean textChanged = text != null && !text.equals(latest.seenText);
        if (!noteChanged && !textChanged) return;
        if (noteChanged) {
            latest.seenState = state;
            latest.seenReason = reason;
            latest.state = state;
            latest.reason = reason;
            latest.noteAt = now;
        }
        if (textChanged) {
            latest.seenText = text;
            latest.text = text;
            latest.textAt = now;
        }
    }

    public synchronized void clear() {
        entries.clear();
    }

    public synchronized JsonObject latest() {
        Entry latest = entries.peekLast();
        JsonObject result = new JsonObject();
        if (latest == null) {
            result.add("provenance", new com.google.gson.JsonPrimitive("unavailable"));
            return result;
        }
        result.addProperty("orderId", latest.id);
        result.addProperty("kind", latest.kind);
        result.addProperty("cursor", latest.cursor);
        result.addProperty("placedAtMs", latest.placedAt);
        result.addProperty("tracked", latest.tracked);
        result.add("state", latest.state == null ? unavailable() : decision(latest.state, NOTE_SOURCE, latest.noteAt));
        result.add("reason", latest.state == null ? unavailable() : decision(latest.reason == null ? "" : latest.reason, NOTE_SOURCE, latest.noteAt));
        result.add("text", latest.text == null ? unavailable() : decision(latest.text, TEXT_SOURCE, latest.textAt));
        return result;
    }

    private static JsonObject decision(String value, String source, long since) {
        JsonObject result = new JsonObject();
        result.addProperty("value", value);
        result.addProperty("provenance", "decision");
        result.addProperty("source", source);
        result.addProperty("sinceMs", since);
        return result;
    }

    private static JsonObject unavailable() {
        JsonObject result = new JsonObject();
        result.addProperty("provenance", "unavailable");
        return result;
    }
}
