package com.hunterbuddy.behavior.hunter.journal.activity;

public final class HunterTally {
    private static final long MS_PER_MINUTE = 60_000L;
    private static final long MINUTES_PER_HOUR = 60L;

    private volatile long startedMs;
    private volatile long endedMs;
    private volatile int turnBacks;
    private volatile int crossings;
    private volatile int regears;
    private volatile long newTrailChunks;
    private volatile double distanceBlocks;

    synchronized void start() {
        startedMs = System.currentTimeMillis();
        endedMs = 0;
        turnBacks = 0;
        crossings = 0;
        regears = 0;
        newTrailChunks = 0;
        distanceBlocks = 0;
    }

    void stop() { if (endedMs == 0) endedMs = System.currentTimeMillis(); }

    public synchronized void turnBack() { turnBacks++; }

    public synchronized void crossing() { crossings++; }

    public synchronized void regear() { regears++; }

    public synchronized void newTrail(int chunks) { newTrailChunks += chunks; }

    public synchronized void distance(double blocks) { distanceBlocks += blocks; }

    public record Report(boolean started, long minutes, long distanceBlocks, long newTrailChunks, int crossings, int regears, int turnBacks) {
        public static final Report NONE = new Report(false, 0, 0, 0, 0, 0, 0);
    }

    public synchronized Report report() {
        if (startedMs == 0) return Report.NONE;
        long minutes = ((endedMs == 0 ? System.currentTimeMillis() : endedMs) - startedMs) / MS_PER_MINUTE;
        return new Report(true, minutes, Math.round(distanceBlocks), newTrailChunks, crossings, regears, turnBacks);
    }

    public synchronized String line() {
        long minutes = ((endedMs == 0 ? System.currentTimeMillis() : endedMs) - startedMs) / MS_PER_MINUTE;
        String duration = minutes >= MINUTES_PER_HOUR ? minutes / MINUTES_PER_HOUR + "h" + String.format("%02d", minutes % MINUTES_PER_HOUR) : minutes + "min";
        return HunterActivity.SESSION + duration + ", " + Math.round(distanceBlocks) + " blocks, " + newTrailChunks + " new chunks, " + count(crossings, "crossing")
            + ", " + count(regears, "regear") + ", " + count(turnBacks, "turn-back");
    }

    private static String count(int value, String noun) { return value + " " + noun + (value == 1 ? "" : "s"); }
}
