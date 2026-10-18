package com.hunterbuddy.behavior.hunter;

import java.util.EnumMap;
import java.util.Map;

public final class HunterSignalCounts {
    private final Map<HunterSignal.Kind, Map<ChunkEra, Long>> counts = new EnumMap<>(HunterSignal.Kind.class);

    public void add(HunterSignal signal) { change(signal, signal.count()); }
    public void reclassify(HunterSignal old, HunterSignal current) { change(old, -old.count()); change(current, current.count()); }

    private void change(HunterSignal signal, long delta) {
        counts.computeIfAbsent(signal.kind(), ignored -> new EnumMap<>(ChunkEra.class))
            .compute(signal.era(), (era, value) -> Math.max(0, (value == null ? 0 : value) + delta));
    }

    public Map<HunterSignal.Kind, Map<ChunkEra, Long>> snapshot() {
        Map<HunterSignal.Kind, Map<ChunkEra, Long>> copy = new EnumMap<>(HunterSignal.Kind.class);
        counts.forEach((kind, eras) -> copy.put(kind, Map.copyOf(eras)));
        return copy;
    }

    public void restore(Map<HunterSignal.Kind, Map<ChunkEra, Long>> saved) {
        if (saved == null) return;
        saved.forEach((kind, eras) -> {
            Map<ChunkEra, Long> copy = new EnumMap<>(ChunkEra.class);
            copy.putAll(eras);
            counts.put(kind, copy);
        });
    }

    public Map<HunterSignal.Kind, Long> totals() {
        Map<HunterSignal.Kind, Long> totals = new EnumMap<>(HunterSignal.Kind.class);
        counts.forEach((kind, eras) -> totals.put(kind, eras.values().stream().mapToLong(Long::longValue).sum()));
        return totals;
    }
}
