package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.HunterBuddyAddon;

final class HunterTrailFrameCost {
    private static final long REPORT_NANOS = 5_000_000_000L;
    private long reportedAt = System.nanoTime();
    private long nanos;
    private long worst;
    private long segments;
    private int frames;

    void note(long took, int drawn) {
        nanos += took;
        worst = Math.max(worst, took);
        segments += drawn;
        frames++;
        long now = System.nanoTime();
        if (now - reportedAt < REPORT_NANOS) return;
        HunterBuddyAddon.LOG.info("HunterBot MAP_TRAILS_FRAME frames=" + frames + " avgMs=" + String.format(java.util.Locale.ROOT, "%.3f", nanos / 1e6 / frames)
            + " worstMs=" + String.format(java.util.Locale.ROOT, "%.3f", worst / 1e6) + " avgSegments=" + segments / frames);
        reportedAt = now;
        nanos = 0;
        worst = 0;
        segments = 0;
        frames = 0;
    }
}
