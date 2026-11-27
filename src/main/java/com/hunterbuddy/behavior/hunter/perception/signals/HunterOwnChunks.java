package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public final class HunterOwnChunks {
    public boolean excludes(HunterSignal signal, HunterDimension dimension, HunterGrid grid) {
        return switch (signal.kind()) {
            case LAVA_FLOW, CHEST, SHULKER -> signal.era() == ChunkEra.MODERN_FRESH_MINE;
            case MOB_OUT_OF_PLACE -> inOurPassage(signal, dimension, grid);
            default -> false;
        };
    }

    private boolean inOurPassage(HunterSignal signal, HunterDimension dimension, HunterGrid grid) {
        return grid.passageZones().stream().anyMatch(zone -> zone.contains(dimension, signal.chunkX(), signal.chunkZ()));
    }
}
