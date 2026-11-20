package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HunterSignalAccumulator {
    private final Map<HunterSignal.Kind, HunterSignal> examples = new EnumMap<>(HunterSignal.Kind.class);
    private final long[] counts = new long[HunterSignal.Kind.values().length];
    private final long seenAt;
    private final ChunkEra era;

    public HunterSignalAccumulator(long seenAt, ChunkEra era) { this.seenAt = seenAt; this.era = era; }

    public void add(HunterSignal.Kind kind, int x, int y, int z) {
        counts[kind.ordinal()]++;
        if (!examples.containsKey(kind)) examples.put(kind, new HunterSignal(kind, x, y, z, seenAt, era));
    }

    public List<HunterSignal> signals() {
        List<HunterSignal> signals = new ArrayList<>();
        examples.forEach((kind, sample) -> signals.add(new HunterSignal(kind, sample.x(), sample.y(), sample.z(),
            seenAt, era, counts[kind.ordinal()], Set.of())));
        return List.copyOf(signals);
    }
}
