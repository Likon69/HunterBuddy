package com.hunterbuddy.behavior.hunter.perception.chunks;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import xaeroplus.Globals;
import xaeroplus.module.ModuleManager;
import xaeroplus.module.impl.OldChunks;
import xaeroplus.module.impl.PaletteNewChunks;

public final class HunterXaeroChunkFlags implements HunterChunkFlags {
    @Override
    public boolean old(int x, int z, HunterDimension dimension) {
        ResourceKey<Level> key = dimension == HunterDimension.NETHER ? Level.NETHER : Level.OVERWORLD;
        OldChunks module = ModuleManager.getModule(OldChunks.class);
        return module != null && module.isOldChunk(x, z, key);
    }

    @Override
    public boolean fresh(int x, int z, HunterDimension dimension) {
        ResourceKey<Level> key = dimension == HunterDimension.NETHER ? Level.NETHER : Level.OVERWORLD;
        PaletteNewChunks module = ModuleManager.getModule(PaletteNewChunks.class);
        return module != null && module.isNewChunk(x, z, key);
    }

    @Override
    public int reliableRegions() {
        return Math.max(3, Globals.minimapScaleMultiplier);
    }

    @Override
    public boolean stored(int x, int z, HunterDimension dimension) {
        ResourceKey<Level> key = dimension == HunterDimension.NETHER ? Level.NETHER : Level.OVERWORLD;
        PaletteNewChunks module = ModuleManager.getModule(PaletteNewChunks.class);
        return module != null && module.isInverseNewChunk(x, z, key);
    }
}
