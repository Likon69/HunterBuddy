package com.hunterbuddy.behavior.hunter;

import java.util.Objects;
import xaeroplus.settings.Settings;

public final class HunterTrailChunks {
    private final HunterChunkFlags flags;

    public HunterTrailChunks() { this(new HunterXaeroChunkFlags()); }

    public HunterTrailChunks(HunterChunkFlags flags) { this.flags = Objects.requireNonNull(flags); }

    public static boolean enabled() {
        return Settings.REGISTRY.paletteNewChunksEnabledSetting.get() && Settings.REGISTRY.paletteNewChunksSaveLoadToDisk.get();
    }

    public ChunkEra era(HunterGrid grid, HunterDimension dimension, int x, int z) {
        HunterCell cell = grid == null ? null : grid.cell(x, z);
        if (flags.old(x, z, dimension) || cell != null && cell.era() == ChunkEra.OLD_112) return ChunkEra.OLD_112;
        if (flags.fresh(x, z, dimension)) return ChunkEra.MODERN_FRESH_MINE;
        if (flags.stored(x, z, dimension)) return ChunkEra.MODERN_STORED;
        return cell == null ? ChunkEra.UNSEEN : cell.era();
    }
}
