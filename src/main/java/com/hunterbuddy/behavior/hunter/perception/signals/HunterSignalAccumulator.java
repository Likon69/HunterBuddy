package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

public final class HunterSignalAccumulator {
    private final Map<HunterSignal.Kind, HunterSignal> examples = new EnumMap<>(HunterSignal.Kind.class);
    private final long[] counts = new long[HunterSignal.Kind.values().length];
    private final Map<HunterSignal.Kind, long[]> blocks = new EnumMap<>(HunterSignal.Kind.class);
    private final long seenAt;
    private final ChunkEra era;

    public HunterSignalAccumulator(long seenAt, ChunkEra era) { this.seenAt = seenAt; this.era = era; }

    public void add(HunterSignal.Kind kind, int x, int y, int z) {
        counts[kind.ordinal()]++;
        if (!examples.containsKey(kind)) examples.put(kind, new HunterSignal(kind, x, y, z, seenAt, era));
        if (counted(kind) && counts[kind.ordinal()] <= HunterSignal.COUNTED_BLOCKS_LIMIT) {
            long[] kept = blocks.get(kind);
            int size = (int) counts[kind.ordinal()];
            kept = kept == null ? new long[1] : java.util.Arrays.copyOf(kept, size);
            kept[size - 1] = BlockPos.asLong(x, y, z);
            blocks.put(kind, kept);
        }
    }

    private static boolean counted(HunterSignal.Kind kind) { return kind == HunterSignal.Kind.CHEST || kind == HunterSignal.Kind.SHULKER; }

    public List<HunterSignal> signals() {
        List<HunterSignal> signals = new ArrayList<>();
        examples.forEach((kind, sample) -> signals.add(new HunterSignal(kind, sample.x(), sample.y(), sample.z(),
            seenAt, era, counts[kind.ordinal()], Set.of(), "", blocks.get(kind))));
        return List.copyOf(signals);
    }
}
