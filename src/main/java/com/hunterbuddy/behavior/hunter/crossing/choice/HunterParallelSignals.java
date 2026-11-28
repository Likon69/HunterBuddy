package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.search.HunterSearchTarget;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

final class HunterParallelSignals {
    private static final int BLOCKS_PER_CHUNK = 16;
    private static final int CHUNK_CENTER = 8;

    private final HunterSettings settings;
    private final Supplier<List<HunterSearchTarget>> targets;

    HunterParallelSignals(HunterSettings settings, Supplier<List<HunterSearchTarget>> targets) {
        this.settings = settings;
        this.targets = targets;
    }

    List<HunterSignal> of(HunterDimension dimension, int chunkX, int chunkZ, long now) {
        int radius = settings.integer("motif-window-chunks");
        List<HunterSignal> signals = new ArrayList<>();
        for (HunterSearchTarget target : targets.get()) {
            if (target.kind() != HunterSearchTarget.Kind.PARALLEL || target.dimension() != dimension) continue;
            if (Math.max(Math.abs(target.chunkX() - chunkX), Math.abs(target.chunkZ() - chunkZ)) > radius) continue;
            signals.add(new HunterSignal(HunterSignal.Kind.PARALLEL, target.chunkX() * BLOCKS_PER_CHUNK + CHUNK_CENTER, 0,
                target.chunkZ() * BLOCKS_PER_CHUNK + CHUNK_CENTER, now, ChunkEra.UNSEEN, 1, Set.of()));
        }
        return signals;
    }
}
