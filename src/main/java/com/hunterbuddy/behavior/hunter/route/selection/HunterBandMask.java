package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.longs.LongCollection;
import it.unimi.dsi.fastutil.longs.LongComparator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

public final class HunterBandMask {
    public static final int BORDER = 1;
    public static final LongComparator ROW_MAJOR = (a, b) -> {
        int rows = Integer.compare(HunterCell.z(a), HunterCell.z(b));
        return rows != 0 ? rows : Integer.compare(HunterCell.x(a), HunterCell.x(b));
    };
    public static final LongComparator COLUMN_MAJOR = (a, b) -> {
        int columns = Integer.compare(HunterCell.x(a), HunterCell.x(b));
        return columns != 0 ? columns : Integer.compare(HunterCell.z(a), HunterCell.z(b));
    };

    private final LongOpenHashSet cells;

    public HunterBandMask(Collection<Long> band) { cells = new LongOpenHashSet(band); }

    private HunterBandMask(LongOpenHashSet cells) { this.cells = cells; }

    public static long[] sorted(LongCollection cells, LongComparator order) {
        long[] sorted = cells.toLongArray();
        LongArrays.quickSort(sorted, order);
        return sorted;
    }

    public boolean at(int x, int z) { return cells.contains(HunterCell.key(x, z)); }

    public boolean contains(long cell) { return cells.contains(cell); }

    public long[] rowMajor() { return sorted(cells, ROW_MAJOR); }

    public long[] columnMajor() { return sorted(cells, COLUMN_MAJOR); }

    public List<Set<Long>> components() {
        List<Set<Long>> components = new ArrayList<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        for (long start : rowMajor()) {
            if (seen.contains(start)) continue;
            components.add(componentFrom(start, seen));
        }
        return components;
    }

    private LongOpenHashSet componentFrom(long start, LongOpenHashSet seen) {
        LongOpenHashSet component = new LongOpenHashSet();
        LongArrayList stack = new LongArrayList();
        stack.add(start);
        seen.add(start);
        while (!stack.isEmpty()) {
            long cell = stack.removeLong(stack.size() - 1);
            component.add(cell);
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                long next = HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz);
                if (cells.contains(next) && seen.add(next)) stack.add(next);
            }
        }
        return component;
    }

    public Set<Long> asCells() { return new LongOpenHashSet(cells); }

    public HunterBandMask closed(double radius) {
        int[] disc = disc(radius);
        return new HunterBandMask(eroded(dilated(disc), disc));
    }

    private LongOpenHashSet dilated(int[] disc) {
        LongOpenHashSet grown = new LongOpenHashSet();
        for (long cell : cells) {
            for (int at = 0; at < disc.length; at += 2) grown.add(HunterCell.key(HunterCell.x(cell) + disc[at], HunterCell.z(cell) + disc[at + 1]));
        }
        return grown;
    }

    private static LongOpenHashSet eroded(LongOpenHashSet grown, int[] disc) {
        LongOpenHashSet kept = new LongOpenHashSet();
        for (long cell : grown) if (surrounded(grown, cell, disc)) kept.add(cell);
        return kept;
    }

    private static boolean surrounded(LongOpenHashSet grown, long cell, int[] disc) {
        for (int at = 0; at < disc.length; at += 2) {
            if (!grown.contains(HunterCell.key(HunterCell.x(cell) + disc[at], HunterCell.z(cell) + disc[at + 1]))) return false;
        }
        return true;
    }

    private static int[] disc(double radius) {
        int reach = (int) Math.ceil(radius);
        IntArrayList offsets = new IntArrayList();
        for (int dz = -reach; dz <= reach; dz++) for (int dx = -reach; dx <= reach; dx++) {
            if (Math.hypot(dx, dz) > radius) continue;
            offsets.add(dx);
            offsets.add(dz);
        }
        return offsets.toIntArray();
    }
}
