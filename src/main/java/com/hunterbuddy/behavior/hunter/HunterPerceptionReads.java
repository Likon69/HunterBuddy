package com.hunterbuddy.behavior.hunter;

import java.util.Arrays;

final class HunterPerceptionReads {
    static final int CAPACITY = 65_536;
    static final int VISITED_FLAG = 1 << 8;
    static final int PREVIOUS_MASK = 0xff;
    final long[] keys = new long[CAPACITY];
    final int[] details = new int[CAPACITY];
    final Object[] values = new Object[CAPACITY];
    final HunterDimension[] dimensions = new HunterDimension[CAPACITY];
    final HunterPerceptionEvent.Kind[] kinds = new HunterPerceptionEvent.Kind[CAPACITY];
    final HunterPerceptionEvent.Time[] times = new HunterPerceptionEvent.Time[CAPACITY];
    final long[] sequences = new long[CAPACITY];
    private HunterPerceptionEvent.Time frame;
    int size;
    long dropped;

    void frame(HunterPerceptionEvent.Time time) { frame = time; }

    void cell(HunterDimension dimension, long key, HunterCell cell, long sequence) {
        int slot = reserve(dimension, key, HunterPerceptionEvent.Kind.CELL_READ, sequence);
        if (slot >= 0) values[slot] = cell;
    }

    void visited(HunterDimension dimension, long key, boolean visited, long sequence) {
        int slot = reserve(dimension, key, HunterPerceptionEvent.Kind.VISITED_READ, sequence);
        if (slot >= 0) details[slot] = visited ? VISITED_FLAG : 0;
    }

    void era(HunterDimension dimension, long key, ChunkEra era, long sequence) {
        int slot = reserve(dimension, key, HunterPerceptionEvent.Kind.KNOWN_READ, sequence);
        if (slot >= 0) values[slot] = era;
    }

    void eraDetails(int previous, boolean visited) {
        if (size == 0 || dropped != 0) return;
        details[size - 1] = previous + 1 | (visited ? VISITED_FLAG : 0);
        if (previous >= 0) kinds[size - 1] = HunterPerceptionEvent.Kind.ERA;
    }

    private int reserve(HunterDimension dimension, long key, HunterPerceptionEvent.Kind kind, long sequence) {
        if (size == CAPACITY) { dropped++; return -1; }
        int slot = size++;
        keys[slot] = key;
        dimensions[slot] = dimension;
        kinds[slot] = kind;
        sequences[slot] = sequence;
        times[slot] = frame;
        details[slot] = 0;
        return slot;
    }

    HunterPerceptionBatch drain(int remaining) {
        if (size == 0) return null;
        HunterPerceptionBatch batch = new HunterPerceptionBatch(this, Math.min(size, remaining));
        clear();
        return batch;
    }

    void clear() {
        Arrays.fill(values, 0, size, null);
        Arrays.fill(times, 0, size, null);
        Arrays.fill(dimensions, 0, size, null);
        Arrays.fill(kinds, 0, size, null);
        size = 0;
        dropped = 0;
    }
}
