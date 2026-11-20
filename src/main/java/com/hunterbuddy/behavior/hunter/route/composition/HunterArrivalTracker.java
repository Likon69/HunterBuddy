package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class HunterArrivalTracker {
    private final Map<Long, Entry> entered = new HashMap<>();
    private Set<Long> cylinder = Set.of();
    private boolean initialized;

    public void move(int x, int z, int radius, long now) {
        Set<Long> next = new HashSet<>();
        for (int dx = -radius - 1; dx <= radius + 1; dx++) for (int dz = -radius - 1; dz <= radius + 1; dz++) {
            int ax = Math.max(0, Math.abs(dx) - 1);
            int az = Math.max(0, Math.abs(dz) - 1);
            if (ax * ax + az * az >= radius * radius) continue;
            long key = HunterCell.key(x + dx, z + dz);
            next.add(key);
            if (!cylinder.contains(key)) entered.put(key, new Entry(now, initialized));
        }
        entered.keySet().retainAll(next);
        cylinder = next;
        initialized = true;
    }

    public Estimate estimate(int x, int z, long now, int memoryDelay, int generationDelay) {
        Entry entry = entered.get(HunterCell.key(x, z));
        if (entry == null) return new Estimate(-1, HunterCell.Arrival.UNKNOWN, Origin.UNKNOWN);
        long delay = Math.max(0, now - entry.time());
        HunterCell.Arrival arrival = delay <= memoryDelay ? HunterCell.Arrival.MEM
            : delay >= generationDelay ? HunterCell.Arrival.GEN : HunterCell.Arrival.DISK;
        Origin origin = entry.frontier() && arrival == HunterCell.Arrival.GEN ? Origin.SELF_ESTIMATE
            : arrival == HunterCell.Arrival.MEM ? Origin.OTHER_ESTIMATE : Origin.UNKNOWN;
        return new Estimate(delay, arrival, origin);
    }

    public void clear() {
        entered.clear();
        cylinder = Set.of();
        initialized = false;
    }

    private record Entry(long time, boolean frontier) {
    }

    public record Estimate(long delay, HunterCell.Arrival arrival, Origin origin) {
    }

    public enum Origin { UNKNOWN, SELF_ESTIMATE, OTHER_ESTIMATE }
}
