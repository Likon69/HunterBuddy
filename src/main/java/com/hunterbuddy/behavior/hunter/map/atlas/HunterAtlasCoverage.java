package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public final class HunterAtlasCoverage {
    private static final int BLOCK = 8;

    public record View(List<HunterAtlasPlan.Block> blocks, int percent, int plannedPercent) {}

    private final Long2ObjectOpenHashMap<Bucket> buckets = new Long2ObjectOpenHashMap<>();
    private final LongSet dirty = new LongOpenHashSet();
    private final boolean live;
    private long total;
    private long observed;
    private long planned;
    private View current;

    private HunterAtlasCoverage(List<HunterLineTrack> tracks, boolean live) {
        this.live = live;
        HunterAtlasPlan.Observation missing = live ? HunterAtlasPlan.Observation.REMAINING : HunterAtlasPlan.Observation.PREVIEW;
        for (HunterLineTrack track : tracks) for (long cell : track.cells()) {
            int x = HunterCell.x(cell), z = HunterCell.z(cell);
            long key = key(x, z);
            buckets.computeIfAbsent(key, ignored -> new Bucket(Math.floorDiv(x, BLOCK) * BLOCK, Math.floorDiv(z, BLOCK) * BLOCK, missing)).include(x, z);
        }
        for (HunterLineTrack track : tracks) for (long cell : track.reachable()) {
            Bucket bucket = buckets.get(key(HunterCell.x(cell), HunterCell.z(cell)));
            if (bucket != null) bucket.plan(HunterCell.x(cell), HunterCell.z(cell));
        }
        for (Long2ObjectMap.Entry<Bucket> entry : buckets.long2ObjectEntrySet()) {
            total += Long.bitCount(entry.getValue().included());
            planned += Long.bitCount(entry.getValue().planned());
            dirty.add(entry.getLongKey());
        }
    }

    public static HunterAtlasCoverage of(List<HunterLineTrack> tracks, boolean live) { return new HunterAtlasCoverage(tracks, live); }

    public void observe(Collection<Long> cells) {
        for (long cell : cells) {
            int x = HunterCell.x(cell), z = HunterCell.z(cell);
            long key = key(x, z);
            Bucket bucket = buckets.get(key);
            if (bucket != null && bucket.observe(x, z)) {
                observed++;
                dirty.add(key);
                current = null;
            }
        }
    }

    public View view() {
        if (current != null && dirty.isEmpty()) return current;
        for (long key : dirty) buckets.get(key).refresh();
        dirty.clear();
        List<HunterAtlasPlan.Block> blocks = new ArrayList<>();
        for (Bucket bucket : buckets.values()) blocks.addAll(bucket.blocks());
        int percent = !live ? HunterActivity.NO_COVERAGE : total == 0 ? 100 : (int) Math.round(100.0 * observed / total);
        current = new View(List.copyOf(blocks), percent, total == 0 ? 100 : (int) Math.round(100.0 * planned / total));
        return current;
    }

    private static long key(int x, int z) { return HunterCell.key(Math.floorDiv(x, BLOCK), Math.floorDiv(z, BLOCK)); }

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
        private List<HunterAtlasPlan.Block> blocks = List.of();

        private Bucket(int x, int z, HunterAtlasPlan.Observation missing) { this.x = x; this.z = z; this.missing = missing; }

        private long included() { return included; }

        private long planned() { return planned; }

        private List<HunterAtlasPlan.Block> blocks() { return blocks; }

        private static long bit(int x, int z) { return 1L << (Math.floorMod(z, BLOCK) * BLOCK + Math.floorMod(x, BLOCK)); }

        private void plan(int x, int z) { planned |= included & bit(x, z); }

        private void include(int x, int z) { included |= bit(x, z); }

        private boolean observe(int x, int z) {
            long bit = bit(x, z);
            if ((included & bit) == 0 || (observed & bit) != 0) return false;
            observed |= bit;
            return true;
        }

        private void refresh() {
            List<HunterAtlasPlan.Block> built = new ArrayList<>();
            partition(new Square(0, 0, BLOCK), built);
            blocks = built;
        }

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
