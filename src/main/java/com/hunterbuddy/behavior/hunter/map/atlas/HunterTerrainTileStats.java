package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.HunterBuddyAddon;
import java.util.concurrent.atomic.AtomicLong;

final class HunterTerrainTileStats {
    private static final long REPORT_NANOS = 5_000_000_000L;

    private final AtomicLong built = new AtomicLong();
    private final AtomicLong empty = new AtomicLong();
    private final AtomicLong unchanged = new AtomicLong();
    private final AtomicLong evicted = new AtomicLong();
    private final AtomicLong nanos = new AtomicLong();
    private long reportedAt = System.nanoTime();

    void built(boolean blank, long took) {
        built.incrementAndGet();
        if (blank) empty.incrementAndGet();
        nanos.addAndGet(took);
    }

    void unchanged(long took) {
        unchanged.incrementAndGet();
        nanos.addAndGet(took);
    }

    void evicted() { evicted.incrementAndGet(); }

    void report(long now, int cached, int wanted, int capacity) {
        if (now - reportedAt < REPORT_NANOS) return;
        reportedAt = now;
        long builds = built.getAndSet(0), blanks = empty.getAndSet(0), same = unchanged.getAndSet(0), gone = evicted.getAndSet(0), took = nanos.getAndSet(0);
        if (builds + same + gone == 0) return;
        HunterBuddyAddon.LOG.info("HunterBot MAP_TERRAIN_TILES built=" + builds + " empty=" + blanks + " unchanged=" + same + " evicted=" + gone
            + " ms=" + took / 1_000_000 + " cached=" + cached + " wanted=" + wanted + " capacity=" + capacity);
    }
}
