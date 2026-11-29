package com.hunterbuddy.behavior.hunter.journal.trace;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.List;
import java.util.function.Supplier;
import com.hunterbuddy.mcp.game.McpDimension;

public final class HunterLogBuffer {
    public record Entry(long number, String time, String dimension, String text) {}
    private static final HunterLogBuffer INSTANCE = new HunterLogBuffer();
    private final ArrayDeque<Entry> entries = new ArrayDeque<>();
    private long number;

    private HunterLogBuffer() {}
    public static HunterLogBuffer get() { return INSTANCE; }

    public void add(String text, String dimension) { add(text, () -> dimension); }

    public synchronized void add(String text, Supplier<String> dimension) {
        try {
            String key;
            try { key = McpDimension.key(dimension.get()); }
            catch (RuntimeException error) { key = "unknown"; }
            if (entries.size() == 5000) entries.removeFirst();
            entries.addLast(new Entry(++number, Instant.now().toString(), key, text));
        } catch (RuntimeException error) { }
    }

    public synchronized List<Entry> tail(int lines, String contains, long since) {
        List<Entry> selected = entries.stream().filter(entry -> entry.number() > since && entry.text().contains(contains)).toList();
        return List.copyOf(selected.subList(Math.max(0, selected.size() - lines), selected.size()));
    }

    public synchronized long next() { return number; }

    public synchronized long first() { return entries.isEmpty() ? number + 1 : entries.getFirst().number(); }

    public synchronized long dropped(long since) { return Math.max(0, first() - since - 1); }
}
