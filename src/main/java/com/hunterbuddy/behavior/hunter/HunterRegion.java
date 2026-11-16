package com.hunterbuddy.behavior.hunter;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class HunterRegion {
    private static final ChunkEra[] ERAS = ChunkEra.values();
    private static final PaletteState[] PALETTES = PaletteState.values();
    private static final HunterCell.Arrival[] ARRIVALS = HunterCell.Arrival.values();
    public static final int CHUNKS = 32;
    public final int x;
    public final int z;
    public final short[] states;
    public final long[] firstSeen;
    public final long[] lastSeen;
    public final int[] arrivalMs;
    public final byte[] widths;
    public final Set<String> nodes = new HashSet<>();
    public final Set<String> segments = new HashSet<>();
    public final Set<String> frontier = new HashSet<>();
    public final Set<String> portals = new HashSet<>();
    public final Set<String> checks = new HashSet<>();
    public final Map<HunterSignal.Key, HunterSignal> signals = new HashMap<>();
    public final int[] signalKinds = new int[1024];
    public long revision;
    public long savedRevision;

    public HunterRegion(int x, int z) {
        this(x, z, new short[1024], new long[1024], new long[1024], new int[1024], new byte[1024]);
    }

    public HunterRegion(int x, int z, short[] states, long[] firstSeen, long[] lastSeen, int[] arrivalMs, byte[] widths) {
        this.x = x;
        this.z = z;
        this.states = states;
        this.firstSeen = firstSeen;
        this.lastSeen = lastSeen;
        this.arrivalMs = arrivalMs;
        this.widths = widths;
    }

    public static long key(int chunkX, int chunkZ) {
        return HunterCell.key(Math.floorDiv(chunkX, CHUNKS), Math.floorDiv(chunkZ, CHUNKS));
    }

    private int index(int chunkX, int chunkZ) {
        return Math.floorMod(chunkZ, CHUNKS) * CHUNKS + Math.floorMod(chunkX, CHUNKS);
    }

    public HunterCell cell(int chunkX, int chunkZ) {
        int index = index(chunkX, chunkZ);
        int packed = states[index] & 0xffff;
        if ((packed & 7) == 0) return null;
        return new HunterCell(chunkX, chunkZ, ERAS[(packed & 7) - 1], firstSeen[index], lastSeen[index],
            PALETTES[packed >> 3 & 7], arrivalMs[index], ARRIVALS[packed >> 6 & 3], packed >> 8);
    }

    public void put(HunterCell cell) {
        int index = index(cell.x(), cell.z());
        HunterCell old = cell(cell.x(), cell.z());
        int flags = cell.flags();
        flags |= (states[index] & 0xffff) >> 8 & HunterCell.VISITED;
        if (old != null) {
            flags |= old.flags() & HunterCell.VISITED;
            if (old.has(HunterCell.FIRST_RECEIPT)) flags = flags & ~(HunterCell.VIRGIN | HunterCell.OLD_FIRST_LOAD_OTHER)
                | old.flags() & (HunterCell.FIRST_RECEIPT | HunterCell.VIRGIN | HunterCell.OLD_FIRST_LOAD_OTHER);
        }
        ChunkEra era = old != null && old.era() == ChunkEra.MODERN_FRESH_MINE ? old.era() : cell.era();
        states[index] = (short) (era.ordinal() + 1 | cell.palette().ordinal() << 3 | cell.arrival().ordinal() << 6 | flags << 8);
        firstSeen[index] = old == null ? cell.firstSeenAt() : old.firstSeenAt();
        lastSeen[index] = cell.seenAt();
        arrivalMs[index] = cell.arrivalMs();
        revision++;
    }

    public void visit(int chunkX, int chunkZ) {
        int index = index(chunkX, chunkZ);
        if (((states[index] & 0xffff) >> 8 & HunterCell.VISITED) != 0) return;
        states[index] |= (short) (HunterCell.VISITED << 8);
        revision++;
    }

    public void lockFirstReceipt(HunterCell observed) {
        int index = index(observed.x(), observed.z());
        if (((states[index] & 0xffff) >> 8 & HunterCell.FIRST_RECEIPT) != 0) return;
        int mask = (HunterCell.FIRST_RECEIPT | HunterCell.VIRGIN) << 8;
        states[index] = (short) (states[index] & ~mask | (observed.flags() << 8 & mask));
        revision++;
    }

    public boolean firstSignal(HunterSignal signal) {
        int index = index(signal.chunkX(), signal.chunkZ());
        int bit = 1 << signal.kind().ordinal();
        if ((signalKinds[index] & bit) != 0) return false;
        signalKinds[index] |= bit;
        revision++;
        return true;
    }

    public void width(int chunkX, int chunkZ, int width) {
        int index = index(chunkX, chunkZ);
        if (widths[index] == width) return;
        widths[index] = (byte) width;
        revision++;
    }
}
