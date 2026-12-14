package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasPlan;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterMemoryStore;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegionMemory;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterSelectionCache;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterSelectionRegions;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineOrder;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTracks;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionBand;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlanner;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import java.util.Collection;
import java.util.HashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.LongPredicate;
import net.minecraft.client.MinecraftClient;

public final class HunterMapVeil {
    private static final HunterMapVeil INSTANCE = new HunterMapVeil();
    private static final Preview EMPTY = new Preview(Set.of(), HunterAtlasPlan.NONE);
    private static final double SLOW_SNAPSHOT_MS = 5;

    private record Signature(List<String> ids, long revision, int liveCells) {}

    private record Preview(Set<Long> band, HunterAtlasPlan plan) {}

    private record Start(double selectionX, double selectionZ, double arrivalX, double arrivalZ) {
        static Start of(HunterDimension selection) {
            var player = MinecraftClient.getInstance().player;
            var world = MinecraftClient.getInstance().world;
            HunterDimension inside = player == null || world == null ? null : HunterDimension.from(world.getRegistryKey().getValue().toString());
            if (inside == null) return new Start(0, 0, 0, 0);
            double x = player.getX() / 16, z = player.getZ() / 16;
            double toArrival = selection.project(1);
            return inside == selection ? new Start(x, z, x * toArrival, z * toArrival) : new Start(x / toArrival, z / toArrival, x, z);
        }
    }

    private final HunterMemoryStore store = HunterMemoryStore.open(ignored -> {});
    private final Map<HunterDimension, List<String>> selected = new HashMap<>();
    private final Map<HunterDimension, Signature> computed = new HashMap<>();
    private final Map<HunterDimension, HunterSelectionPlanner.Job<Preview>> pending = new HashMap<>();
    private String server;
    private HunterRegionMemory regions;
    private HunterSettings settings = HunterSettings.defaults();

    private HunterMapVeil() {}

    public static HunterMapVeil instance() { return INSTANCE; }

    public synchronized void select(String server, HunterDimension dimension, Collection<String> ids) {
        this.server = server;
        selected.put(dimension, List.copyOf(new LinkedHashSet<>(ids)));
        computed.remove(dimension);
        cancel(dimension);
        if (ids.isEmpty()) publish(dimension, EMPTY);
        refresh(dimension);
    }

    public synchronized void refresh(String server) {
        this.server = server;
        for (HunterDimension dimension : HunterDimension.values()) refresh(dimension);
    }

    public synchronized void live(String server, HunterRegionMemory memory, HunterSettings settings) {
        this.server = server;
        this.settings = settings;
        regions = memory;
        for (HunterDimension dimension : HunterDimension.values()) refresh(dimension);
    }

    public synchronized void offline() {
        regions = null;
        computed.clear();
    }

    private void cancel(HunterDimension dimension) {
        HunterSelectionPlanner.Job<Preview> running = pending.remove(dimension);
        if (running != null) running.cancel();
    }

    private void refresh(HunterDimension dimension) {
        if (server == null) return;
        collect(dimension);
        List<String> ids = selected.getOrDefault(dimension, List.of());
        if (ids.isEmpty()) return;
        HunterGrid grid = regions == null ? null : regions.grid(dimension);
        Map<String, HunterTrailMap.Branch> live = new LinkedHashMap<>();
        if (grid != null) for (String id : ids) {
            HunterTrailMap.Branch branch = grid.trailMap().branch(id);
            if (branch != null) live.put(id, branch);
        }
        if (live.size() == ids.size()) fromMemory(dimension, ids, live, grid);
        else fromFiles(dimension, ids);
    }

    private void collect(HunterDimension dimension) {
        HunterSelectionPlanner.Job<Preview> reading = pending.get(dimension);
        if (reading == null || !reading.done()) return;
        pending.remove(dimension);
        try {
            publish(dimension, reading.join());
        } catch (RuntimeException failure) {
            HunterBuddyAddon.LOG.warn("HunterBot MAP_VEIL failed: " + failure);
            publish(dimension, EMPTY);
        }
    }

    private void fromMemory(HunterDimension dimension, List<String> ids, Map<String, HunterTrailMap.Branch> live, HunterGrid grid) {
        Signature signature = new Signature(ids, -1, live.values().stream().mapToInt(branch -> branch.line().size()).sum());
        if (signature.equals(computed.get(dimension))) return;
        computed.put(dimension, signature);
        cancel(dimension);
        long started = System.nanoTime();
        HunterLineTracks.Projection projection = projection(dimension);
        HunterSelectionPlanner.Selection selection = new HunterSelectionPlanner.Selection(dimension, ids, Map.copyOf(live), List.copyOf(grid.trailMap().junctions()));
        LongPredicate trail = grid.trailSnapshot(HunterSelectionBand.regionsAround(selection.branches(), projection.viewCells()));
        double snapshot = (System.nanoTime() - started) / 1e6;
        if (snapshot > SLOW_SNAPSHOT_MS) HunterBuddyAddon.LOG.debug("HunterBot MAP_VEIL snapshot ms=" + String.format(Locale.ROOT, "%.2f", snapshot));
        Start start = Start.of(dimension);
        pending.put(dimension, HunterSelectionPlanner.submit(HunterSelectionPlanner.Lane.VEIL, () -> preview(selection, ground(start, trail, projection), start, projection)));
    }

    private void fromFiles(HunterDimension dimension, List<String> ids) {
        long started = System.nanoTime();
        readFiles(dimension, ids);
        HunterMapSlow.note("fromFiles ids=" + ids.size(), started);
    }

    private void readFiles(HunterDimension dimension, List<String> ids) {
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, dimension);
        Signature signature = new Signature(ids, atlas.branchRevision(), 0);
        if (signature.equals(computed.get(dimension))) return;
        Set<Long> keys = atlas.lineRegions(ids);
        if (keys.isEmpty()) return;
        var paths = atlas.selectionPaths(new HashSet<>(ids));
        String sourceServer = server;
        computed.put(dimension, signature);
        cancel(dimension);
        Set<Long> around = new LinkedHashSet<>(keys);
        for (long key : keys) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) around.add(HunterCell.key(HunterCell.x(key) + dx, HunterCell.z(key) + dz));
        Start start = Start.of(dimension);
        HunterLineTracks.Projection projection = projection(dimension);
        pending.put(dimension, HunterSelectionPlanner.then(HunterSelectionRegions.preview(store, server, dimension, around, new HashSet<>(ids)).thenApply(data -> {
            HunterSelectionCache.put(sourceServer, dimension, data.branches(), System.currentTimeMillis());
            Map<String, HunterTrailMap.Branch> combined = new HashMap<>(paths);
            combined.putAll(data.branches());
            return new HunterSelectionRegions.Data(Map.copyOf(combined), data.junctions(), data.trail());
        }), HunterSelectionPlanner.Lane.VEIL,
            data -> preview(new HunterSelectionPlanner.Selection(dimension, ids, data.branches(), data.junctions()), ground(start, data.trail(), projection), start, projection)));
    }

    private static HunterSelectionPlanner.Ground ground(Start start, LongPredicate trail, HunterLineTracks.Projection projection) {
        return new HunterSelectionPlanner.Ground(new HunterGroundPoint(start.selectionX(), start.selectionZ()), trail, projection.viewCells());
    }

    private HunterLineTracks.Projection projection(HunterDimension dimension) {
        return HunterLineTracks.projection(dimension, settings, MinecraftClient.getInstance().options.getClampedViewDistance());
    }

    private void publish(HunterDimension dimension, Preview preview) {
        HunterAtlasMaps.atlas(server, dimension).veil(new LongOpenHashSet(preview.band()));
        HunterAtlasMaps.atlas(server, dimension.opposite()).previewOfOtherSelection(preview.plan());
        HunterAtlasMaps.atlas(server, dimension).previewOfOwnSelection(preview.plan().withoutTransit().scaled(1 / dimension.project(1)));
    }

    private static Preview preview(HunterSelectionPlanner.Selection selection, HunterSelectionPlanner.Ground ground, Start start, HunterLineTracks.Projection projection) {
        if (selection.branches().isEmpty()) return EMPTY;
        long started = System.nanoTime();
        HunterSelectionPlanner.Plan planned = HunterSelectionPlanner.compute(HunterSelectionPlanner.input(selection, ground), projection);
        List<HunterLineTrack> ordered = HunterLineOrder.of(planned.tracks(), start.arrivalX(), start.arrivalZ());
        HunterBuddyAddon.LOG.debug("HunterBot MAP_VEIL ids=" + selection.ids().size() + " cells=" + planned.band().size() + " ms="
            + String.format(Locale.ROOT, "%.2f", (System.nanoTime() - started) / 1e6));
        return new Preview(planned.band(), HunterAtlasPlan.of(ordered, HunterAtlasPlan.transitBetween(ordered), null));
    }
}
