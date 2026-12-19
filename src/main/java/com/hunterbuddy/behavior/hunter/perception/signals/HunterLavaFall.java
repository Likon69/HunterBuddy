package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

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

    private static final class Tally {
        int found;
        int suspended;
        int arrived;
        int total;
        int longest;
        int arrivedHeight;
        int suspendedFall;

        void add(Fall fall) {
            found++;
            total += fall.length();
            longest = Math.max(longest, fall.length());
            if (fall.state() == State.SUSPENDED) { suspended++; suspendedFall = Math.max(suspendedFall, fall.length()); }
            else if (fall.state() == State.ARRIVED) { arrived++; arrivedHeight = Math.max(arrivedHeight, fall.length()); }
        }

        HunterLavaColumns.Reading reading() { return new HunterLavaColumns.Reading(suspended, arrived, arrivedHeight, suspendedFall); }

        double mean() { return found == 0 ? 0.0 : (double) total / found; }
    }

    static Fall scan(Cell[] column, int startDepth) {
        boolean solidAbove = true;
        int fall = 0;
        for (int index = 0; index < column.length; index++) {
            Cell cell = column[index];
            if (cell == Cell.LAVA && (fall > 0 || solidAbove && index < startDepth)) fall++;
            else if (fall > 0) return new Fall(fall, cell == Cell.AIR ? State.SUSPENDED : State.ARRIVED);
            solidAbove = cell == Cell.SOLID;
        }
        return new Fall(fall, fall > 0 ? State.UNKNOWN : State.ARRIVED);
    }

    public void read(LevelChunk chunk, HunterDimension dimension, ChunkEra era, String arrival) {
        if (dimension != HunterDimension.NETHER) return;
        long started = System.nanoTime();
        Tally tally = tally(chunk);
        String biome = biome(chunk);
        if (!biome.equals(BASALT_DELTAS)) columns.firstReading(chunk.getPos().x(), chunk.getPos().z(), tally.reading());
        if (logging.getAsBoolean()) log.accept(line(chunk, tally, new Context(era, arrival, biome), started));
    }

    private record Context(ChunkEra era, String arrival, String biome) {}

    private static Tally tally(LevelChunk chunk) {
        Tally tally = new Tally();
        for (int dx = 0; dx < BLOCKS_PER_CHUNK; dx++) for (int dz = 0; dz < BLOCKS_PER_CHUNK; dz++) {
            Fall fall = fallFromCeiling(chunk, chunk.getPos().getMinBlockX() + dx, chunk.getPos().getMinBlockZ() + dz);
            if (fall.length() >= MIN_FALL) tally.add(fall);
        }
        return tally;
    }

    private static String biome(LevelChunk chunk) {
        return chunk.getNoiseBiome(chunk.getPos().x() * BIOME_CELLS_PER_CHUNK + BIOME_CENTRE, BIOME_SAMPLE_Y >> 2,
            chunk.getPos().z() * BIOME_CELLS_PER_CHUNK + BIOME_CENTRE).unwrapKey().map(key -> key.identifier().getPath()).orElse("unknown");
    }

    private String line(LevelChunk chunk, Tally tally, Context context, long started) {
        double highway = highways.distance(HunterDimension.NETHER, chunk.getPos().getMinBlockX() + BLOCKS_PER_CHUNK / 2.0, chunk.getPos().getMinBlockZ() + BLOCKS_PER_CHUNK / 2.0);
        return "LAVA_FALL chunk=" + chunk.getPos().x() + "," + chunk.getPos().z() + " era=" + context.era() + " arrival=" + context.arrival() + " columns=" + tally.found
            + " suspended=" + tally.suspended + " arrived=" + tally.arrived + " unknown=" + (tally.found - tally.suspended - tally.arrived)
            + " meanFall=" + String.format(Locale.ROOT, "%.1f", tally.mean()) + " maxFall=" + tally.longest
            + " biome=" + context.biome() + " highwayBlocks=" + Math.round(highway) + " ms=" + String.format(Locale.ROOT, "%.2f", (System.nanoTime() - started) / 1e6);
    }

    private static Fall fallFromCeiling(LevelChunk chunk, int x, int z) {
        Fall fall = scan(column(chunk, x, z, LOWEST_Y), CEILING_Y - LOWEST_Y);
        return fall.state() == State.UNKNOWN ? scan(column(chunk, x, z, chunk.getMinY()), CEILING_Y - LOWEST_Y) : fall;
    }

    private static Cell[] column(LevelChunk chunk, int x, int z, int lowest) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Cell[] column = new Cell[CEILING_Y - lowest];
        for (int y = CEILING_Y - 1; y >= lowest; y--) {
            BlockState state = chunk.getBlockState(pos.set(x, y, z));
            column[CEILING_Y - 1 - y] = state.is(Blocks.LAVA) ? Cell.LAVA : state.isAir() ? Cell.AIR : Cell.SOLID;
        }
        return column;
    }
}
