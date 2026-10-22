package com.hunterbuddy.behavior.hunter;

import net.minecraft.registry.RegistryKey;
import net.minecraft.world.World;
import xaeroplus.module.ModuleManager;
import xaeroplus.module.impl.OldChunks;
import xaeroplus.module.impl.PaletteNewChunks;

public final class HunterXaeroChunkFlags implements HunterChunkFlags {
    @Override
    public boolean old(int x, int z, HunterDimension dimension) {
        RegistryKey<World> key = dimension == HunterDimension.NETHER ? World.NETHER : World.OVERWORLD;
        OldChunks module = ModuleManager.getModule(OldChunks.class);
        return module != null && module.isOldChunk(x, z, key);
    }

    @Override
    public boolean fresh(int x, int z, HunterDimension dimension) {
        RegistryKey<World> key = dimension == HunterDimension.NETHER ? World.NETHER : World.OVERWORLD;
        PaletteNewChunks module = ModuleManager.getModule(PaletteNewChunks.class);
        return module != null && module.isNewChunk(x, z, key);
    }

    @Override
    public boolean stored(int x, int z, HunterDimension dimension) {
        RegistryKey<World> key = dimension == HunterDimension.NETHER ? World.NETHER : World.OVERWORLD;
        PaletteNewChunks module = ModuleManager.getModule(PaletteNewChunks.class);
        return module != null && module.isInverseNewChunk(x, z, key);
    }
}
