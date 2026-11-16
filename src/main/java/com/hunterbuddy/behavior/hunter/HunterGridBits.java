package com.hunterbuddy.behavior.hunter;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public record HunterGridBits(int version, List<Entry> regions) {
    static final int VERSION = 1;
    static final HunterGridBits EMPTY = new HunterGridBits(VERSION, List.of());

    public HunterGridBits {
        if (version != VERSION) throw new IllegalArgumentException("Unsupported hunter grid bits version " + version + "; expected " + VERSION);
        regions = regions == null ? List.of() : List.copyOf(regions);
    }

    public record Entry(long key, long[] received, long[] flown) {
        public Entry {
            if (received == null || flown == null || received.length != HunterChunkBits.WORDS || flown.length != HunterChunkBits.WORDS) {
                throw new IllegalArgumentException("Invalid hunter grid bits region " + key);
            }
        }
    }

    static HunterGridBits of(Map<Long, long[]> received, Map<Long, long[]> flown) {
        Set<Long> keys = new TreeSet<>(received.keySet());
        keys.addAll(flown.keySet());
        return new HunterGridBits(VERSION, keys.stream().map(key -> new Entry(key,
            received.getOrDefault(key, new long[HunterChunkBits.WORDS]), flown.getOrDefault(key, new long[HunterChunkBits.WORDS]))).toList());
    }

    HunterGridBits withoutFlown() {
        return new HunterGridBits(version, regions.stream().map(entry -> new Entry(entry.key(), entry.received(), new long[HunterChunkBits.WORDS])).toList());
    }
}
