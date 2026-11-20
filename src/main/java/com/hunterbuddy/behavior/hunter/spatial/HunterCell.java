package com.hunterbuddy.behavior.hunter.spatial;

import com.hunterbuddy.behavior.hunter.perception.chunks.PaletteState;

public record HunterCell(int x, int z, ChunkEra era, long firstSeenAt, long seenAt,
                         PaletteState palette, int arrivalMs, Arrival arrival, int flags) {
    public static final int FIRST_RECEIPT = 1;
    public static final int VIRGIN = 2;
    public static final int OLD_FIRST_LOAD_OTHER = 4;
    public static final int VISITED = 8;
    public static final int MODERN_BIOME = 16;
    public static final int PLAINS_BIOME = 32;

    public boolean has(int flag) {
        return (flags & flag) != 0;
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
