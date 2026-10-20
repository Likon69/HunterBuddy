package com.hunterbuddy.behavior.hunter;

import net.minecraft.registry.RegistryKey;
import net.minecraft.world.World;
import xaeroplus.module.ModuleManager;
import xaeroplus.module.impl.OldChunks;
import xaeroplus.module.impl.PaletteNewChunks;
import xaeroplus.settings.Settings;

public final class HunterTrailChunks {
    public static boolean enabled() {
        return Settings.REGISTRY.paletteNewChunksEnabledSetting.get() && Settings.REGISTRY.paletteNewChunksSaveLoadToDisk.get();
    }

    public ChunkEra era(HunterGrid grid, HunterDimension dimension, int x, int z) {
        RegistryKey<World> key = dimension == HunterDimension.NETHER ? World.NETHER : World.OVERWORLD;
        HunterCell cell = grid == null ? null : grid.cell(x, z);
        OldChunks old = ModuleManager.getModule(OldChunks.class);
        if (old != null && old.isOldChunk(x, z, key) || cell != null && cell.era() == ChunkEra.OLD_112) return ChunkEra.OLD_112;
        PaletteNewChunks palette = ModuleManager.getModule(PaletteNewChunks.class);
        if (palette != null && palette.isNewChunk(x, z, key)) return ChunkEra.MODERN_FRESH_MINE;
        if (palette != null && palette.isInverseNewChunk(x, z, key)) return ChunkEra.MODERN_STORED;
        return cell == null ? ChunkEra.UNSEEN : cell.era();
    }
}
