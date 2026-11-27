package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class HunterAtlasCoverage {
    private static final int BLOCK = 8;
    record View(List<HunterAtlasPlan.Block> blocks, int percent, int plannedPercent) {}

    private HunterAtlasCoverage() {}

    static View of(List<HunterLineTrack> tracks, Set<Long> seen) {
        var buckets = new Long2ObjectOpenHashMap<Bucket>();
        HunterAtlasPlan.Observation missing = seen == null ? HunterAtlasPlan.Observation.PREVIEW : HunterAtlasPlan.Observation.REMAINING;
        for (HunterLineTrack track : tracks) for (long cell : track.cells()) {
            int x = HunterCell.x(cell), z = HunterCell.z(cell);
            long key = HunterCell.key(Math.floorDiv(x, BLOCK), Math.floorDiv(z, BLOCK));
            Bucket bucket = buckets.computeIfAbsent(key, ignored -> new Bucket(Math.floorDiv(x, BLOCK) * BLOCK, Math.floorDiv(z, BLOCK) * BLOCK, missing));
            bucket.include(x, z, seen != null && seen.contains(cell) ? HunterAtlasPlan.Observation.OBSERVED : missing);
        }
        for (HunterLineTrack track : tracks) for (long cell : track.reachable()) {
            int x = HunterCell.x(cell), z = HunterCell.z(cell);
            Bucket bucket = buckets.get(HunterCell.key(Math.floorDiv(x, BLOCK), Math.floorDiv(z, BLOCK)));
            if (bucket != null) bucket.plan(x, z);
        }
        List<HunterAtlasPlan.Block> blocks = new ArrayList<>();
        long total = 0, observed = 0, planned = 0;
        for (Bucket bucket : buckets.values()) {
            bucket.append(blocks);
            total += Long.bitCount(bucket.included());
            observed += Long.bitCount(bucket.observed());
            planned += Long.bitCount(bucket.planned());
        }
        int percent = seen == null ? HunterActivity.NO_COVERAGE : total == 0 ? 100 : (int) Math.round(100.0 * observed / total);
        return new View(List.copyOf(blocks), percent, total == 0 ? 100 : (int) Math.round(100.0 * planned / total));
    }

    private record Square(int x, int z, int size) {
        long mask() {
            long row = (1L << size) - 1, mask = 0;
            for (int dz = 0; dz < size; dz++) mask |= row << ((z + dz) * BLOCK + x);
            return mask;
        }
    }

    private static final class Bucket {
        private final int x;
        private final int z;
        private final HunterAtlasPlan.Observation missing;
        private long included;
        private long observed;
        private long planned;

        private Bucket(int x, int z, HunterAtlasPlan.Observation missing) { this.x = x; this.z = z; this.missing = missing; }

        private long included() { return included; }

        private long observed() { return observed; }

        private long planned() { return planned; }

        private void plan(int x, int z) { planned |= included & 1L << (Math.floorMod(z, BLOCK) * BLOCK + Math.floorMod(x, BLOCK)); }

        private void include(int x, int z, HunterAtlasPlan.Observation observation) {
            long bit = 1L << (Math.floorMod(z, BLOCK) * BLOCK + Math.floorMod(x, BLOCK));
            included |= bit;
            if (observation == HunterAtlasPlan.Observation.OBSERVED) observed |= bit;
        }

        private void append(List<HunterAtlasPlan.Block> blocks) { partition(new Square(0, 0, BLOCK), blocks); }

        private void partition(Square square, List<HunterAtlasPlan.Block> blocks) {
            long mask = square.mask(), present = included & mask, seen = observed & mask;
            if (present == 0) return;
            if (present == mask && (seen == 0 || seen == mask)) {
                blocks.add(new HunterAtlasPlan.Block(x + square.x(), z + square.z(), square.size(), seen == mask ? HunterAtlasPlan.Observation.OBSERVED : missing));
                return;
            }
            int half = square.size() / 2;
            partition(new Square(square.x(), square.z(), half), blocks);
            partition(new Square(square.x() + half, square.z(), half), blocks);
            partition(new Square(square.x(), square.z() + half, half), blocks);
            partition(new Square(square.x() + half, square.z() + half, half), blocks);
        }
    }
}
