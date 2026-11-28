package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import java.util.Locale;
import java.util.function.BooleanSupplier;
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
    private static final String BASALT_DELTAS = "basalt_deltas";
    private static final int BIOME_CELLS_PER_CHUNK = 4;
    private static final int BIOME_CENTRE = 2;

    private final Consumer<String> log;
    private final BooleanSupplier logging;
    private final HunterLavaColumns columns;
    private final HunterHighways highways = new HunterHighways();

    public HunterLavaFall(Consumer<String> log, BooleanSupplier logging, HunterLavaColumns columns) {
        this.log = log;
        this.logging = logging;
        this.columns = columns;
    }

    enum Cell { SOLID, AIR, LAVA }

    enum State { SUSPENDED, ARRIVED, UNKNOWN }

    record Fall(int length, State state) {}

    static Fall scan(Cell[] column) {
        boolean solidAbove = true;
        int fall = 0;
        for (int index = 0; index < column.length; index++) {
            Cell cell = column[index];
            if (cell == Cell.LAVA && (fall > 0 || solidAbove)) fall++;
            else if (fall > 0) return new Fall(fall, cell == Cell.AIR ? State.SUSPENDED : State.ARRIVED);
            solidAbove = cell == Cell.SOLID;
        }
        return new Fall(fall, fall > 0 ? State.UNKNOWN : State.ARRIVED);
    }

    public void read(WorldChunk chunk, HunterDimension dimension, ChunkEra era, String arrival) {
        if (dimension != HunterDimension.NETHER) return;
        long started = System.nanoTime();
        int found = 0;
        int suspended = 0;
        int arrived = 0;
        int totalFall = 0;
        int longest = 0;
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int originX = chunk.getPos().getStartX(), originZ = chunk.getPos().getStartZ();
        for (int dx = 0; dx < BLOCKS_PER_CHUNK; dx++) for (int dz = 0; dz < BLOCKS_PER_CHUNK; dz++) {
            Fall fall = fallFromCeiling(chunk, pos, originX + dx, originZ + dz);
            if (fall.length() < MIN_FALL) continue;
            found++;
            if (fall.state() == State.SUSPENDED) suspended++;
            else if (fall.state() == State.ARRIVED) arrived++;
            totalFall += fall.length();
            longest = Math.max(longest, fall.length());
        }
        String biome = chunk.getBiomeForNoiseGen(chunk.getPos().x * BIOME_CELLS_PER_CHUNK + BIOME_CENTRE, BIOME_SAMPLE_Y >> 2,
            chunk.getPos().z * BIOME_CELLS_PER_CHUNK + BIOME_CENTRE).getKey().map(key -> key.getValue().getPath()).orElse("unknown");
        if (!biome.equals(BASALT_DELTAS)) columns.firstReading(chunk.getPos().x, chunk.getPos().z, suspended, arrived);
        if (!logging.getAsBoolean()) return;
        double highway = highways.distance(dimension, originX + BLOCKS_PER_CHUNK / 2.0, originZ + BLOCKS_PER_CHUNK / 2.0);
        log.accept("LAVA_FALL chunk=" + chunk.getPos().x + "," + chunk.getPos().z + " era=" + era + " arrival=" + arrival + " columns=" + found
            + " suspended=" + suspended + " arrived=" + arrived + " unknown=" + (found - suspended - arrived) + " meanFall=" + String.format(Locale.ROOT, "%.1f", found == 0 ? 0.0 : (double) totalFall / found) + " maxFall=" + longest
            + " biome=" + biome + " highwayBlocks=" + Math.round(highway) + " ms=" + String.format(Locale.ROOT, "%.2f", (System.nanoTime() - started) / 1e6));
    }

    private static Fall fallFromCeiling(WorldChunk chunk, BlockPos.Mutable pos, int x, int z) {
        Cell[] column = new Cell[CEILING_Y - LOWEST_Y];
        for (int y = CEILING_Y - 1; y >= LOWEST_Y; y--) {
            BlockState state = chunk.getBlockState(pos.set(x, y, z));
            column[CEILING_Y - 1 - y] = state.isOf(Blocks.LAVA) ? Cell.LAVA : state.isAir() ? Cell.AIR : Cell.SOLID;
        }
        return scan(column);
    }
}
