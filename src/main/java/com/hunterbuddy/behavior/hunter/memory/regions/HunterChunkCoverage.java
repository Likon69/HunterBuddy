package com.hunterbuddy.behavior.hunter.memory.regions;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class HunterChunkCoverage {
    private final Set<Long> loadedChunks = new HashSet<>();
    private final HunterChunkBits received = new HunterChunkBits();
    private final HunterChunkBits flown = new HunterChunkBits();
    private boolean restored;
    private volatile HunterGridBits.Rect[] zones = new HunterGridBits.Rect[0];
    private boolean zonesChanged;
    private long perceptionRevision;
    private final Set<Long> changedRegions = new HashSet<>();
    public void loaded(long key) {
        received.add(key);
        if (loadedChunks.add(key)) {
            perceptionRevision++;
            changedRegions.add(HunterRegion.key(HunterCell.x(key), HunterCell.z(key)));
        }
    }
    public boolean isLoaded(long key) { return loadedChunks.contains(key); }
    public boolean wasReceived(long key) { return received.has(key); }
    public boolean wasFlown(long key) { return flown.has(key); }
    public void noteFlown(long key) { flown.add(key); }
    public long flownRevision() { return flown.revision(); }
    public Map<Long, long[]> flownBits() { return flown.copy(); }
    public Optional<HunterGridBits> bits() {
        if (!restored || !received.changed() && !flown.changed() && !zonesChanged) return Optional.empty();
        zonesChanged = false;
        return Optional.of(HunterGridBits.of(received.snapshot(), flown.snapshot(), List.of(zones)));
    }
    public void restoreBits(HunterGridBits bits) {
        bits.regions().forEach(entry -> {
            changedRegions.add(entry.key());
            received.merge(entry.key(), entry.received());
            flown.merge(entry.key(), entry.flown());
        });
        zones = bits.forgotten().stream().filter(zone -> !received(zone)).toArray(HunterGridBits.Rect[]::new);
        zonesChanged = zones.length != bits.forgotten().size();
        restored = true;
    }

    public boolean forgotten(int x, int z) {
        for (HunterGridBits.Rect zone : zones) if (zone.contains(x, z)) return true;
        return false;
    }

    private boolean received(HunterGridBits.Rect zone) {
        for (int x = zone.minX(); x <= zone.maxX(); x++) for (int z = zone.minZ(); z <= zone.maxZ(); z++) if (!wasReceived(HunterCell.key(x, z))) return false;
        return true;
    }
    public long perceptionRevision() { return perceptionRevision; }
    public Set<Long> drainChangedRegions() {
        Set<Long> drained = Set.copyOf(changedRegions);
        changedRegions.clear();
        return drained;
    }
    public void publishLoaded(Set<Long> keys) {
        if (loadedChunks.equals(keys)) return;
        for (long key : loadedChunks) if (!keys.contains(key)) changedRegions.add(HunterRegion.key(HunterCell.x(key), HunterCell.z(key)));
        for (long key : keys) if (!loadedChunks.contains(key)) changedRegions.add(HunterRegion.key(HunterCell.x(key), HunterCell.z(key)));
        loadedChunks.clear();
        loadedChunks.addAll(keys);
        keys.forEach(received::add);
        perceptionRevision++;
    }

    void noteCellChanged(HunterCell cell) {
        perceptionRevision++;
        changedRegions.add(HunterRegion.key(cell.x(), cell.z()));
    }

    void noteRegionChanged(long key) { changedRegions.add(key); }
}
