package com.hunterbuddy.behavior.hunter.journal.activity;

import java.util.Arrays;
import java.util.List;
import java.util.OptionalLong;

public final class HunterJournal {
    public static final int CAPACITY = 500;
    private static final HunterJournal INSTANCE = new HunterJournal();

    private final Ring[] rings = new Ring[HunterJournalTab.values().length];
    private volatile boolean running;
    private static final long NANOS_PER_MILLI = 1_000_000;
    private static final long NO_STAMP = Long.MIN_VALUE;

    private volatile HunterActivity activity = HunterActivity.WAITING;
    private volatile long activityStamp = NO_STAMP;
    private final HunterTally tally = new HunterTally();
    private volatile HunterActivity stopped;
    private volatile List<HunterInfoRow> info = List.of();

    private HunterJournal() {
        for (int i = 0; i < rings.length; i++) rings[i] = new Ring();
    }

    public static HunterJournal get() { return INSTANCE; }

    public boolean running() { return running; }
    public HunterTally tally() { return tally; }
    HunterActivity activity() { return activity; }
    HunterActivity stopped() { return stopped; }
    public void stopped(HunterActivity next) { stopped = next; }
    public void activity(HunterActivity next) {
        activity = next;
        activityStamp = next == HunterActivity.WAITING ? NO_STAMP : System.nanoTime();
    }

    public OptionalLong activityAgeMs() {
        long stamp = activityStamp;
        return stamp == NO_STAMP ? OptionalLong.empty() : OptionalLong.of(Math.max(0, (System.nanoTime() - stamp) / NANOS_PER_MILLI));
    }
    public List<HunterInfoRow> info() { return info; }
    public void info(List<HunterInfoRow> rows) { info = List.copyOf(rows); }

    public synchronized void begin() {
        for (Ring ring : rings) ring.clear();
        info = List.of();
        activity = HunterActivity.WAITING;
        activityStamp = NO_STAMP;
        stopped = null;
        tally.start();
        running = true;
    }

    public void end() { tally.stop(); running = false; activity = HunterActivity.WAITING; activityStamp = NO_STAMP; }

    public synchronized void add(String line) {
        HunterJournalEntry entry = HunterJournalEntry.of(line);
        if (entry == null) return;
        rings[HunterJournalTab.INFO.ordinal()].add(entry);
        rings[entry.tab().ordinal()].add(entry);
    }

    public synchronized int size(HunterJournalTab tab) { return rings[tab.ordinal()].size; }
    public synchronized long total(HunterJournalTab tab) { return rings[tab.ordinal()].total; }

    public synchronized void copy(HunterJournalTab tab, int from, int count, List<HunterJournalEntry> out) {
        Ring ring = rings[tab.ordinal()];
        for (int i = from; i < from + count && i < ring.size; i++) out.add(ring.get(i));
    }

    private static final class Ring {
        private final HunterJournalEntry[] entries = new HunterJournalEntry[CAPACITY];
        private int head;
        private int size;
        private long total;

        void add(HunterJournalEntry entry) {
            entries[(head + size) % CAPACITY] = entry;
            if (size < CAPACITY) size++;
            else head = (head + 1) % CAPACITY;
            total++;
        }

        HunterJournalEntry get(int index) { return entries[(head + index) % CAPACITY]; }

        void clear() {
            Arrays.fill(entries, null);
            head = 0;
            size = 0;
        }
    }
}
