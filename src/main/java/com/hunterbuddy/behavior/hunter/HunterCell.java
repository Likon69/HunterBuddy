package com.hunterbuddy.behavior.hunter;

import java.util.List;

public record HunterCell(int x, int z, ChunkEra era, long firstSeenAt, long seenAt,
                         PaletteState palette, long arrivalMs, Arrival arrival, List<String> evidence) {
    public HunterCell {
        evidence = List.copyOf(evidence);
    }

    public static long key(int x, int z) {
        return (long) x << 32 | z & 0xffffffffL;
    }

    public static int x(long key) {
        return (int) (key >> 32);
    }

    public static int z(long key) {
        return (int) key;
    }

    public enum Arrival { UNKNOWN, MEM, DISK, GEN }
}
