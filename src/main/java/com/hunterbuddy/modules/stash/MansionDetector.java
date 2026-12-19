package com.hunterbuddy.modules.stash;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

public final class MansionDetector {
    private static final int CHUNK_CENTER = 8;

    private MansionDetector() {
    }

    public static boolean isMansion(LevelChunk chunk) {
        if (!chunk.hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE)) return false;
        int surface = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, CHUNK_CENTER, CHUNK_CENTER);
        return isDarkForest(chunk, surface) && hasMansionWood(chunk);
    }

    private static boolean isDarkForest(LevelChunk chunk, int surface) {
        Level world = chunk.getLevel();
        BlockPos center = new BlockPos(
            chunk.getPos().getMinBlockX() + CHUNK_CENTER, surface, chunk.getPos().getMinBlockZ() + CHUNK_CENTER);
        Holder<Biome> biome = world.getBiome(center);
        return biome.is(Biomes.DARK_FOREST);
    }

    private static boolean hasMansionWood(LevelChunk chunk) {
        boolean birch = false;
        boolean darkOak = false;
        for (LevelChunkSection section : chunk.getSections()) {
            if (section == null || section.hasOnlyAir()) continue;
            birch |= section.maybeHas(state -> state.is(Blocks.BIRCH_PLANKS));
            darkOak |= section.maybeHas(state -> state.is(Blocks.DARK_OAK_PLANKS) || state.is(Blocks.DARK_OAK_LOG));
        }
        return birch && darkOak;
    }
}
