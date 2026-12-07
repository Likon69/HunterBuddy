package com.hunterbuddy.behavior.hunter.memory.regions;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.HashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Map;

final class HunterChunkBits {
    static final int WORDS = HunterRegion.CHUNKS * HunterRegion.CHUNKS / Long.SIZE;
    private final Long2ObjectOpenHashMap<long[]> regions = new Long2ObjectOpenHashMap<>();
    private boolean changed;
    private long revision;

    void add(long chunk) {
        int bit = bit(chunk);
        int word = bit / Long.SIZE;
        long[] words = regions.computeIfAbsent(region(chunk), ignored -> new long[WORDS]);
        long before = words[word];
        words[word] = before | 1L << bit % Long.SIZE;
        if (words[word] != before) {
            changed = true;
            revision++;
        }
    }

    boolean changed() { return changed; }

    long revision() { return revision; }

    Map<Long, long[]> copy() {
        Map<Long, long[]> copy = new HashMap<>();
        regions.forEach((region, words) -> copy.put(region, words.clone()));
        return copy;
    }

    Map<Long, long[]> snapshot() {
        changed = false;
        Map<Long, long[]> copy = new HashMap<>();
        regions.forEach((region, words) -> copy.put(region, words.clone()));
        return copy;
    }

    void merge(long region, long[] words) {
        long[] own = regions.computeIfAbsent(region, ignored -> new long[WORDS]);
        for (int word = 0; word < WORDS; word++) own[word] |= words[word];
        revision++;
    }

    boolean has(long chunk) {
        long[] words = regions.get(region(chunk));
        int bit = bit(chunk);
        return words != null && (words[bit / Long.SIZE] & 1L << bit % Long.SIZE) != 0;
    }

    private static long region(long chunk) {
        return HunterRegion.key(HunterCell.x(chunk), HunterCell.z(chunk));
    }

    private static int bit(long chunk) {
        return Math.floorMod(HunterCell.z(chunk), HunterRegion.CHUNKS) * HunterRegion.CHUNKS + Math.floorMod(HunterCell.x(chunk), HunterRegion.CHUNKS);
    }
}
