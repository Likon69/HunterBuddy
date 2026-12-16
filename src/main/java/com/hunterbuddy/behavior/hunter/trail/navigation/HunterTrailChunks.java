package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZone;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.perception.chunks.HunterChunkFlags;
import com.hunterbuddy.behavior.hunter.perception.chunks.HunterXaeroChunkFlags;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterCellKnowledge;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import xaeroplus.settings.Settings;

public final class HunterTrailChunks {
    public static final int ALLOWED_REACH = 2;
    private final HunterChunkFlags flags;
    private final Set<HunterPassageZone> used = ConcurrentHashMap.newKeySet();
    private volatile List<HunterPassageZone> zones = List.of();
    private volatile Consumer<String> log = line -> {};
    private final Supplier<HunterTrailKind> kind;

    public HunterTrailChunks(Supplier<HunterTrailKind> kind) { this(new HunterXaeroChunkFlags(), kind); }

    public HunterTrailChunks(HunterChunkFlags flags, Supplier<HunterTrailKind> kind) {
        this.flags = Objects.requireNonNull(flags);
        this.kind = Objects.requireNonNull(kind);
    }

    public static boolean enabled() {
        return Settings.REGISTRY.paletteNewChunksEnabledSetting.get() && Settings.REGISTRY.paletteNewChunksSaveLoadToDisk.get();
    }

    public double distance(HunterGrid grid, HunterDimension dimension, int x, int z, int reach) {
        double best = Double.POSITIVE_INFINITY;
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            double distance = Math.hypot(dx, dz);
            if (distance <= reach && distance < best && era(grid, dimension, x + dx, z + dz).trail()) best = distance;
        }
        return best;
    }

    void passageZones(List<HunterPassageZone> next, Consumer<String> sink) {
        zones = List.copyOf(next);
        log = Objects.requireNonNull(sink);
        used.retainAll(zones);
    }

    public boolean allowed(HunterGrid grid, HunterDimension dimension, int x, int z) {
        return nearTrail(grid, dimension, x, z) || zoneAt(dimension, x, z) != null;
    }

    private boolean nearTrail(HunterGrid grid, HunterDimension dimension, int x, int z) {
        for (int dx = -ALLOWED_REACH; dx <= ALLOWED_REACH; dx++) for (int dz = -ALLOWED_REACH; dz <= ALLOWED_REACH; dz++) {
            if (Math.hypot(dx, dz) <= ALLOWED_REACH && era(grid, dimension, x + dx, z + dz).trail()) return true;
        }
        return false;
    }

    public boolean interrupts(HunterGrid grid, HunterDimension dimension, int x, int z) {
        return kind.get() == HunterTrailKind.MODERN_ONLY && rawEra(grid, dimension, x, z) == ChunkEra.OLD_112;
    }

    void noteZoneUse(HunterGrid grid, HunterDimension dimension, int x, int z) {
        if (nearTrail(grid, dimension, x, z)) return;
        HunterPassageZone zone = zoneAt(dimension, x, z);
        if (zone != null && used.add(zone)) log.accept("PASSAGE_ZONE_USED " + zone.describe() + " at=" + x + "," + z);
    }

    private HunterPassageZone zoneAt(HunterDimension dimension, int x, int z) {
        for (HunterPassageZone zone : zones) if (zone.contains(dimension, x, z)) return zone;
        return null;
    }

    public HunterCellKnowledge knowledge(HunterGrid grid, HunterDimension dimension, long key) {
        int x = HunterCell.x(key);
        int z = HunterCell.z(key);
        HunterCell cell = grid == null ? null : grid.cell(x, z);
        boolean loaded = grid != null && grid.isLoaded(key);
        if (!loaded) return new HunterCellKnowledge(HunterCellKnowledge.State.UNKNOWN, HunterCellKnowledge.Source.UNOBSERVED, ChunkEra.UNSEEN);
        if (flags.old(x, z, dimension) && !storedOverOld(x, z, dimension)) return classified(admitted(ChunkEra.OLD_112), HunterCellKnowledge.Source.XAERO_OLD);
        if (flags.fresh(x, z, dimension)) return classified(admitted(ChunkEra.MODERN_FRESH_MINE), HunterCellKnowledge.Source.XAERO_FRESH);
        if (flags.stored(x, z, dimension)) return classified(admitted(ChunkEra.MODERN_STORED), HunterCellKnowledge.Source.XAERO_STORED);
        if (cell == null || cell.era() == ChunkEra.UNSEEN) return new HunterCellKnowledge(HunterCellKnowledge.State.PENDING, HunterCellKnowledge.Source.LOADED, ChunkEra.UNSEEN);
        return classified(admitted(cell.era()), HunterCellKnowledge.Source.PALETTE);
    }

    public HunterCellKnowledge remembered(HunterGrid grid, HunterDimension dimension, long key) {
        if (grid == null || grid.isLoaded(key)) return knowledge(grid, dimension, key);
        HunterCell cell = grid.cell(HunterCell.x(key), HunterCell.z(key));
        if (cell == null || cell.era() == ChunkEra.UNSEEN) return knowledge(grid, dimension, key);
        boolean modern = cell.era() == ChunkEra.OLD_112 && storedOverOld(cell.x(), cell.z(), dimension);
        return classified(admitted(modern ? ChunkEra.MODERN_STORED : cell.era()), HunterCellKnowledge.Source.PALETTE);
    }

    private boolean storedOverOld(int x, int z, HunterDimension dimension) {
        return kind.get() == HunterTrailKind.MODERN_ONLY && flags.stored(x, z, dimension);
    }

    public HunterCellKnowledge.Source shownSource(HunterCellKnowledge known, HunterDimension dimension, long key) {
        return flags.old(HunterCell.x(key), HunterCell.z(key), dimension) ? HunterCellKnowledge.Source.XAERO_OLD : known.source();
    }

    private static HunterCellKnowledge classified(ChunkEra era, HunterCellKnowledge.Source source) {
        return new HunterCellKnowledge(era.trail() ? HunterCellKnowledge.State.TRAIL
            : era == ChunkEra.MODERN_FRESH_MINE || era == ChunkEra.MODERN_FRESH_OTHER ? HunterCellKnowledge.State.FRESH : HunterCellKnowledge.State.OUTSIDE, source, era);
    }

    private ChunkEra admitted(ChunkEra raw) { return kind.get().admits(raw) ? raw : ChunkEra.MODERN_UNCERTAIN; }

    HunterTrailKind kind() { return kind.get(); }

    public boolean follows(ChunkEra era) { return admitted(era).trail(); }

    public boolean neverLoaded(HunterGrid grid, HunterDimension dimension, int x, int z) {
        if (grid == null || grid.isLoaded(HunterCell.key(x, z)) || grid.wasReceived(HunterCell.key(x, z))) return false;
        return grid.forgotten(x, z) || grid.cell(x, z) == null && era(grid, dimension, x, z) == ChunkEra.UNSEEN;
    }

    public int reliableRegions() { return flags.reliableRegions(); }

    public ChunkEra era(HunterGrid grid, HunterDimension dimension, int x, int z) {
        return admitted(rawEra(grid, dimension, x, z));
    }

    public boolean excluded(HunterGrid grid, HunterDimension dimension, int x, int z) {
        if (kind.get() == HunterTrailKind.BOTH) return false;
        ChunkEra raw = rawEra(grid, dimension, x, z);
        return raw.trail() && !admitted(raw).trail();
    }

    public ChunkEra rawEra(HunterGrid grid, HunterDimension dimension, int x, int z) {
        HunterCell cell = grid == null ? null : grid.cell(x, z);
        if ((flags.old(x, z, dimension) || cell != null && cell.era() == ChunkEra.OLD_112) && !storedOverOld(x, z, dimension)) return ChunkEra.OLD_112;
        if (flags.fresh(x, z, dimension)) return ChunkEra.MODERN_FRESH_MINE;
        if (flags.stored(x, z, dimension)) return ChunkEra.MODERN_STORED;
        return cell == null ? ChunkEra.UNSEEN : cell.era();
    }
}
