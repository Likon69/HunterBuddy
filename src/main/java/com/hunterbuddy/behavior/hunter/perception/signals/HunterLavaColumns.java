package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;

public final class HunterLavaColumns {
    public record Reading(int suspended, int arrived, int arrivedHeight, int suspendedFall) {}

    public record Counts(int suspended, int arrived, int arrivedHeight, int suspendedFall, int order) {
        static Counts of(Reading reading, int order) {
            return new Counts(reading.suspended(), reading.arrived(), reading.arrivedHeight(), reading.suspendedFall(), order);
        }

        public boolean any() { return suspended + arrived > 0; }
    }

    private final Long2ObjectOpenHashMap<Counts> chunks = new Long2ObjectOpenHashMap<>();
    private final List<Long> received = new ArrayList<>();

    public synchronized void firstReading(int chunkX, int chunkZ, Reading reading) {
        long cell = HunterCell.key(chunkX, chunkZ);
        if (chunks.containsKey(cell)) return;
        chunks.put(cell, Counts.of(reading, received.size()));
        received.add(cell);
    }

    public synchronized Counts of(int chunkX, int chunkZ) { return chunks.get(HunterCell.key(chunkX, chunkZ)); }

    public synchronized List<Long> receivedSince(int order) { return List.copyOf(received.subList(Math.min(order, received.size()), received.size())); }
}
