package com.hunterbuddy.behavior.hunter;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import xaeroplus.settings.Settings;

public final class HunterTrailChunks {
    public static final int ALLOWED_REACH = 2;
    private final HunterChunkFlags flags;
    private final Set<HunterPassageZone> used = ConcurrentHashMap.newKeySet();
    private volatile List<HunterPassageZone> zones = List.of();
    private volatile Consumer<String> log = line -> {};

    public HunterTrailChunks() { this(new HunterXaeroChunkFlags()); }

    public HunterTrailChunks(HunterChunkFlags flags) { this.flags = Objects.requireNonNull(flags); }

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

    void noteZoneUse(HunterGrid grid, HunterDimension dimension, int x, int z) {
        if (nearTrail(grid, dimension, x, z)) return;
        HunterPassageZone zone = zoneAt(dimension, x, z);
        if (zone != null && used.add(zone)) log.accept("PASSAGE_ZONE_USED " + zone.describe() + " at=" + x + "," + z);
    }

    private HunterPassageZone zoneAt(HunterDimension dimension, int x, int z) {
        for (HunterPassageZone zone : zones) if (zone.contains(dimension, x, z)) return zone;
        return null;
    }

    public ChunkEra era(HunterGrid grid, HunterDimension dimension, int x, int z) {
        HunterCell cell = grid == null ? null : grid.cell(x, z);
        ChunkEra era = flags.old(x, z, dimension) || cell != null && cell.era() == ChunkEra.OLD_112 ? ChunkEra.OLD_112
            : flags.fresh(x, z, dimension) ? ChunkEra.MODERN_FRESH_MINE
            : flags.stored(x, z, dimension) ? ChunkEra.MODERN_STORED : cell == null ? ChunkEra.UNSEEN : cell.era();
        HunterPerceptionLog.read(grid, dimension, HunterCell.key(x, z), era);
        return era;
    }
}
