package com.hunterbuddy.behavior.hunter;

import java.util.Arrays;

final class HunterPerceptionRegion {
    private static final int REGION_CELLS = 32 * 32;
    private static final int WORD_SHIFT = 6;
    private static final int WORD_BITS = Long.SIZE;
    final HunterDimension dimension;
    final Object session;
    private final long[] cells = new long[REGION_CELLS / WORD_BITS];
    private final long[] visits = new long[REGION_CELLS / WORD_BITS];
    private final long[] eras = new long[REGION_CELLS / WORD_BITS];
    private final byte[] previousEras = new byte[REGION_CELLS];
    private long revision = Long.MIN_VALUE;

    HunterPerceptionRegion(HunterDimension dimension, Object session) {
        this.dimension = dimension;
        this.session = session;
    }

    void revision(long current) {
        if (revision == current) return;
        Arrays.fill(cells, 0);
        Arrays.fill(visits, 0);
        Arrays.fill(eras, 0);
        revision = current;
    }

    boolean cell(int index) { return first(cells, index); }
    boolean visited(int index) { return first(visits, index); }

    int era(int index, ChunkEra era) {
        boolean first = first(eras, index);
        int previous = first ? -1 : previousEras[index];
        previousEras[index] = (byte) era.ordinal();
        return previous;
    }

    private boolean first(long[] bits, int index) {
        int word = index >> WORD_SHIFT;
        long mask = 1L << index;
        if ((bits[word] & mask) != 0) return false;
        bits[word] |= mask;
        return true;
    }

    static int index(long key) {
        return Math.floorMod(HunterCell.z(key), 32) * 32 + Math.floorMod(HunterCell.x(key), 32);
    }
}
