package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.WorldChunk;

public final class HunterLavaFall {
    private static final int CEILING_Y = 127;
    private static final int LOWEST_Y = 96;
    private static final int MIN_FALL = 2;
    private static final int BIOME_SAMPLE_Y = 110;
    private static final int BLOCKS_PER_CHUNK = 16;
    private static final int BIOME_CELLS_PER_CHUNK = 4;
    private static final int BIOME_CENTRE = 2;

    private final Consumer<String> log;
    private final HunterHighways highways = new HunterHighways();

    public HunterLavaFall(Consumer<String> log) { this.log = log; }

    public void read(WorldChunk chunk, HunterDimension dimension, ChunkEra era, String arrival) {
        if (dimension != HunterDimension.NETHER) return;
        long started = System.nanoTime();
        int columns = 0;
        int totalFall = 0;
        int longest = 0;
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int originX = chunk.getPos().getStartX(), originZ = chunk.getPos().getStartZ();
        for (int dx = 0; dx < BLOCKS_PER_CHUNK; dx++) for (int dz = 0; dz < BLOCKS_PER_CHUNK; dz++) {
            int fall = fallFromCeiling(chunk, pos, originX + dx, originZ + dz);
            if (fall < MIN_FALL) continue;
            columns++;
            totalFall += fall;
            longest = Math.max(longest, fall);
        }
        String biome = chunk.getBiomeForNoiseGen(chunk.getPos().x * BIOME_CELLS_PER_CHUNK + BIOME_CENTRE, BIOME_SAMPLE_Y >> 2,
            chunk.getPos().z * BIOME_CELLS_PER_CHUNK + BIOME_CENTRE).getKey().map(key -> key.getValue().getPath()).orElse("unknown");
        double highway = highways.distance(dimension, originX + BLOCKS_PER_CHUNK / 2.0, originZ + BLOCKS_PER_CHUNK / 2.0);
        log.accept("LAVA_FALL chunk=" + chunk.getPos().x + "," + chunk.getPos().z + " era=" + era + " arrival=" + arrival + " columns=" + columns
            + " meanFall=" + String.format(Locale.ROOT, "%.1f", columns == 0 ? 0.0 : (double) totalFall / columns) + " maxFall=" + longest
            + " biome=" + biome + " highwayBlocks=" + Math.round(highway) + " ms=" + String.format(Locale.ROOT, "%.2f", (System.nanoTime() - started) / 1e6));
    }

    private static int fallFromCeiling(WorldChunk chunk, BlockPos.Mutable pos, int x, int z) {
        boolean solidAbove = true;
        int fall = 0;
        for (int y = CEILING_Y - 1; y >= LOWEST_Y; y--) {
            BlockState state = chunk.getBlockState(pos.set(x, y, z));
            boolean lava = state.isOf(Blocks.LAVA);
            if (lava && (fall > 0 || solidAbove)) fall++;
            else if (fall > 0) return fall;
            solidAbove = !lava && !state.isAir();
        }
        return fall;
    }
}
