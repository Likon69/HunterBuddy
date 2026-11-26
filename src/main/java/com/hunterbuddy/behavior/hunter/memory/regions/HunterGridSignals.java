package com.hunterbuddy.behavior.hunter.memory.regions;

import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignalCounts;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignalPolicy;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTrailCensus;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

final class HunterGridSignals {
    private record EntityKind(UUID id, HunterSignal.Kind kind) {}

    private final Map<Long, HunterRegion> regions;
    private final HunterSignalCounts signalCounts;
    private final HunterTrailCensus census;
    private final BiConsumer<Integer, Integer> nodesNear;
    private final Map<EntityKind, HunterSignal.Key> entitySignals = new HashMap<>();

    HunterGridSignals(Map<Long, HunterRegion> regions, HunterSignalCounts signalCounts, HunterTrailCensus census, BiConsumer<Integer, Integer> nodesNear) {
        this.regions = regions;
        this.signalCounts = signalCounts;
        this.census = census;
        this.nodesNear = nodesNear;
    }

    public boolean put(HunterSignal signal, int limit) {
        HunterRegion region = regions.get(HunterRegion.key(signal.chunkX(), signal.chunkZ()));
        if (region == null) throw new IllegalStateException("Signal region is not loaded");
        if (!signal.entities().isEmpty()) {
            Set<UUID> fresh = unseenEntities(signal);
            if (fresh.isEmpty()) return false;
            signal = new HunterSignal(signal.kind(), signal.x(), signal.y(), signal.z(), signal.seenAt(), signal.era(), fresh.size(), fresh, signal.note());
        }
        HunterSignal old = region.signals().get(signal.key());
        if (old != null) signal = old.merge(signal);
        if (old == null) {
            if (region.signals().size() >= limit) {
                region.signals().values().stream().filter(kept -> !kept.kind().lasting()).sorted(java.util.Comparator.comparingLong(HunterSignal::seenAt))
                    .limit(region.signals().size() - limit + 1).toList().forEach(oldest -> {
                        region.forgetSignal(oldest.key());
                        oldest.entities().forEach(id -> entitySignals.remove(new EntityKind(id, oldest.kind())));
                    });
            }
            signalCounts.add(signal);
        } else if (old.count() != signal.count() || old.era() != signal.era()) signalCounts.reclassify(old, signal);
        census.noteSignal(signal.kind(), signal.era(), old == null ? 0 : old.count(), signal.count());
        region.noteSignal(signal.key(), signal);
        HunterSignal.Key key = signal.key();
        HunterSignal.Kind kind = signal.kind();
        signal.entities().forEach(id -> entitySignals.put(new EntityKind(id, kind), key));
        region.changes().noteChanged();
        nodesNear.accept(signal.chunkX(), signal.chunkZ());
        return region.firstSignal(signal);
    }

    private Set<UUID> unseenEntities(HunterSignal signal) {
        Set<UUID> fresh = new HashSet<>(signal.entities());
        fresh.removeIf(id -> entitySignals.containsKey(new EntityKind(id, signal.kind())));
        return fresh;
    }

    public List<HunterSignal> near(double x, double z, int radius, long now, HunterSignalPolicy policy) {
        List<HunterSignal> found = new ArrayList<>();
        int minX = Math.floorDiv((int) Math.floor(x - radius), 512);
        int maxX = Math.floorDiv((int) Math.floor(x + radius), 512);
        int minZ = Math.floorDiv((int) Math.floor(z - radius), 512);
        int maxZ = Math.floorDiv((int) Math.floor(z + radius), 512);
        for (int rx = minX; rx <= maxX; rx++) for (int rz = minZ; rz <= maxZ; rz++) {
            HunterRegion region = regions.get(HunterCell.key(rx, rz));
            if (region == null) continue;
            for (HunterSignal signal : region.signals().values()) {
                if (signal.active(now, policy) && Math.hypot(signal.x() + .5 - x, signal.z() + .5 - z) <= radius) found.add(signal);
            }
        }
        return found;
    }

    void install(HunterRegion region, List<HunterSignal> signals) {
        for (HunterSignal signal : signals) {
            region.noteSignal(signal.key(), signal);
            region.firstSignal(signal);
            signal.entities().forEach(id -> entitySignals.putIfAbsent(new EntityKind(id, signal.kind()), signal.key()));
        }
    }

    void evict(HunterRegion region) {
        region.signals().values().forEach(signal -> signal.entities().forEach(id -> entitySignals.remove(new EntityKind(id, signal.kind()), signal.key())));
    }
}
