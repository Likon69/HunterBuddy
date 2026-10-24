package com.hunterbuddy.behavior.hunter;

public final class HunterOwnChunks {
    public boolean excludes(HunterSignal signal, HunterDimension dimension, HunterGrid grid) {
        return switch (signal.kind()) {
            case LAVA_FLOW -> signal.era() == ChunkEra.MODERN_FRESH_MINE;
            case MOB_OUT_OF_PLACE -> inOurPassage(signal, dimension, grid);
            default -> false;
        };
    }

    private boolean inOurPassage(HunterSignal signal, HunterDimension dimension, HunterGrid grid) {
        return grid.passageZones.stream().anyMatch(zone -> zone.contains(dimension, signal.chunkX(), signal.chunkZ()));
    }
}
