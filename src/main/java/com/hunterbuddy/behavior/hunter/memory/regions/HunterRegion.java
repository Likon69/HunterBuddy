package com.hunterbuddy.behavior.hunter.memory.regions;

import com.hunterbuddy.behavior.hunter.perception.chunks.PaletteState;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class HunterRegion {
    private static final ChunkEra[] ERAS = ChunkEra.values();
    private static final PaletteState[] PALETTES = PaletteState.values();
    private static final HunterCell.Arrival[] ARRIVALS = HunterCell.Arrival.values();
    public static final int CHUNKS = 32;
    private final int x;
    private final int z;
    private final short[] states;
    private final long[] firstSeen;
    private final long[] lastSeen;
    private final int[] arrivalMs;
    private final byte[] widths;
    private final Set<String> nodes = new HashSet<>();
    private final Set<String> segments = new HashSet<>();
    private final Set<String> frontier = new HashSet<>();
    private final Set<String> portals = new HashSet<>();
    private final Set<String> checks = new HashSet<>();
    private final Map<HunterSignal.Key, HunterSignal> signals = new HashMap<>();
    private final int[] signalKinds = new int[1024];
    private final HunterRegionChanges changes = new HunterRegionChanges();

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

    public static int indexOf(int chunkX, int chunkZ) {
        return Math.floorMod(chunkZ, CHUNKS) * CHUNKS + Math.floorMod(chunkX, CHUNKS);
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

    public boolean[] trailMask() {
        boolean[] mask = new boolean[states.length];
        for (int index = 0; index < states.length; index++) {
            int era = states[index] & 7;
            mask[index] = era != 0 && ERAS[era - 1].trail();
        }
        return mask;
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
        changes.noteChanged();
    }

    public void visit(int chunkX, int chunkZ) {
        int index = index(chunkX, chunkZ);
        if (((states[index] & 0xffff) >> 8 & HunterCell.VISITED) != 0) return;
        states[index] |= (short) (HunterCell.VISITED << 8);
        changes.noteChanged();
    }

    public void lockFirstReceipt(HunterCell observed) {
        int index = index(observed.x(), observed.z());
        if (((states[index] & 0xffff) >> 8 & HunterCell.FIRST_RECEIPT) != 0) return;
        int mask = (HunterCell.FIRST_RECEIPT | HunterCell.VIRGIN) << 8;
        states[index] = (short) (states[index] & ~mask | (observed.flags() << 8 & mask));
        changes.noteChanged();
    }

    public boolean firstSignal(HunterSignal signal) {
        int index = index(signal.chunkX(), signal.chunkZ());
        int bit = 1 << signal.kind().ordinal();
        if ((signalKinds[index] & bit) != 0) return false;
        signalKinds[index] |= bit;
        changes.noteChanged();
        return true;
    }

    public void width(int chunkX, int chunkZ, int width) {
        int index = index(chunkX, chunkZ);
        if (widths[index] == width) return;
        widths[index] = (byte) width;
        changes.noteChanged();
    }

    int[] arrivalMsSnapshot() { return arrivalMs.clone(); }
    Set<String> checks() { return java.util.Collections.unmodifiableSet(checks); }
    long[] firstSeenSnapshot() { return firstSeen.clone(); }
    Set<String> frontier() { return java.util.Collections.unmodifiableSet(frontier); }
    long[] lastSeenSnapshot() { return lastSeen.clone(); }
    public Set<String> nodes() { return java.util.Collections.unmodifiableSet(nodes); }
    Set<String> portals() { return java.util.Collections.unmodifiableSet(portals); }
    public Set<String> segments() { return java.util.Collections.unmodifiableSet(segments); }
    int[] signalKindsSnapshot() { return signalKinds.clone(); }
    Map<HunterSignal.Key,HunterSignal> signals() { return java.util.Collections.unmodifiableMap(signals); }
    short[] statesSnapshot() { return states.clone(); }
    public byte[] widthsSnapshot() { return widths.clone(); }
    public int x() { return x; }
    public int z() { return z; }

    public HunterRegionChanges changes() { return changes; }
    short stateAt(int index) { return states[index]; }
    void restoreSignalKinds(int[] saved) { System.arraycopy(saved, 0, signalKinds, 0, saved.length); }
    void removeSegment(String id) { segments.remove(id); changes.noteChanged(); }
    void removeFrontier(String id) { frontier.remove(id); changes.noteChanged(); }
    boolean retainCheck(String id) { return checks.add(id); }
    boolean retainFrontier(String id) { return frontier.add(id); }
    boolean retainNode(String id) { return nodes.add(id); }
    boolean forgetNode(Object id) { return nodes.remove(id); }
    boolean retainPortal(String id) { return portals.add(id); }
    boolean forgetPortal(Object id) { return portals.remove(id); }
    boolean retainSegment(String id) { return segments.add(id); }
    HunterSignal noteSignal(HunterSignal.Key key, HunterSignal signal) { return signals.put(key, signal); }
    HunterSignal forgetSignal(Object key) { return signals.remove(key); }
}
