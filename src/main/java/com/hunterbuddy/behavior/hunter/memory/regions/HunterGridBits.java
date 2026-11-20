package com.hunterbuddy.behavior.hunter.memory.regions;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public record HunterGridBits(int version, List<Entry> regions, List<Rect> forgotten) {
    static final int VERSION = 1;
    static final int MAX_ZONES = 16;
    static final HunterGridBits EMPTY = new HunterGridBits(VERSION, List.of(), List.of());

    public HunterGridBits {
        if (version != VERSION) throw new IllegalArgumentException("Unsupported hunter grid bits version " + version + "; expected " + VERSION);
        regions = regions == null ? List.of() : List.copyOf(regions);
        forgotten = forgotten == null ? List.of() : List.copyOf(forgotten);
    }

    public HunterGridBits(int version, List<Entry> regions) { this(version, regions, List.of()); }

    public record Rect(int minX, int maxX, int minZ, int maxZ) {
        public boolean contains(int x, int z) { return x >= minX && x <= maxX && z >= minZ && z <= maxZ; }
    }

    public record Entry(long key, long[] received, long[] flown) {
        public Entry {
            if (received == null || flown == null || received.length != HunterChunkBits.WORDS || flown.length != HunterChunkBits.WORDS) {
                throw new IllegalArgumentException("Invalid hunter grid bits region " + key);
            }
        }
    }

    static HunterGridBits of(Map<Long, long[]> received, Map<Long, long[]> flown, List<Rect> forgotten) {
        Set<Long> keys = new TreeSet<>(received.keySet());
        keys.addAll(flown.keySet());
        return new HunterGridBits(VERSION, keys.stream().map(key -> new Entry(key,
            received.getOrDefault(key, new long[HunterChunkBits.WORDS]), flown.getOrDefault(key, new long[HunterChunkBits.WORDS]))).toList(), forgotten);
    }

    HunterGridBits withoutFlown() {
        return new HunterGridBits(version, regions.stream().map(entry -> new Entry(entry.key(), entry.received(), new long[HunterChunkBits.WORDS])).toList(), forgotten);
    }

    HunterGridBits withZone(Rect zone) {
        List<Rect> zones = new java.util.ArrayList<>(forgotten);
        zones.add(zone);
        while (zones.size() > MAX_ZONES) zones.removeFirst();
        return new HunterGridBits(version, regions, zones);
    }

    HunterGridBits withoutExplored(Rect zone) {
        return new HunterGridBits(version, regions.stream().map(entry -> new Entry(entry.key(), cleared(entry.received(), entry.key(), zone),
            cleared(entry.flown(), entry.key(), zone))).toList(), forgotten);
    }

    private static long[] cleared(long[] words, long key, Rect zone) {
        long[] copy = words.clone();
        for (int index = 0; index < HunterRegion.CHUNKS * HunterRegion.CHUNKS; index++) {
            if (zone.contains(HunterCell.x(key) * HunterRegion.CHUNKS + index % HunterRegion.CHUNKS,
                HunterCell.z(key) * HunterRegion.CHUNKS + index / HunterRegion.CHUNKS)) copy[index / Long.SIZE] &= ~(1L << index % Long.SIZE);
        }
        return copy;
    }
}
