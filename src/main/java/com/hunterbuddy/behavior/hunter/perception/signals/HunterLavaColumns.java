package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

public final class HunterLavaColumns {
    public record Counts(int suspended, int arrived) {
        public boolean any() { return suspended + arrived > 0; }

        public boolean mostlySuspended() { return suspended > arrived; }

        public boolean mostlyArrived() { return arrived > suspended; }
    }

    private final Long2ObjectOpenHashMap<Counts> chunks = new Long2ObjectOpenHashMap<>();

    public synchronized void firstReading(int chunkX, int chunkZ, int suspended, int arrived) {
        chunks.putIfAbsent(HunterCell.key(chunkX, chunkZ), new Counts(suspended, arrived));
    }

    public synchronized Counts of(int chunkX, int chunkZ) { return chunks.get(HunterCell.key(chunkX, chunkZ)); }

    public synchronized int size() { return chunks.size(); }
}
