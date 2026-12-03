package com.hunterbuddy.behavior.hunter.memory.regions;

import java.util.function.LongPredicate;
import com.hunterbuddy.behavior.hunter.memory.session.HunterPilotState;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteReset;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.trail.map.HunterLineBit;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.MinecraftClient;

public final class HunterRegionMemory implements AutoCloseable, HunterRouteRegions {
    private final MinecraftClient client;
    private final HunterSettings settings;
    private final Consumer<String> log;
    private final HunterWorldSession world;
    private final HunterMemoryStore store;
    private final CompletableFuture<HunterMemory> loading;
    private final HunterRegionCache cache;
    private HunterMemory memory;
    private long lastSave;
    private CompletableFuture<Void> saving = CompletableFuture.completedFuture(null);

    public HunterRegionMemory(MinecraftClient client, HunterSettings settings, Consumer<String> log, HunterWorldSession world) {
        this.client = client;
        this.settings = settings;
        this.log = log;
        this.world = world;
        store = HunterMemoryStore.open(log);
        loading = store.load();
        cache = new HunterRegionCache(store, settings, log);
    }

    public void load() {
        if (memory == null && loading.isDone()) {
            try { memory = loading.join(); }
            catch (RuntimeException ex) { throw new IllegalStateException("Hunter memory unavailable; original file preserved", ex); }
        }
    }

    public void tick(int x, int z) {
        long started = System.nanoTime();
        try {
            cache.tick(memory, world.server(), world.dimension(), x, z);
            cache.tick(memory, world.server(), world.dimension().opposite(), (int) Math.floor(world.dimension().project(client.player.getX()) / 16),
                (int) Math.floor(world.dimension().project(client.player.getZ()) / 16));
        } finally {
            HunterGrid grid = grid();
            if (grid != null) grid.measurements().regions(System.nanoTime() - started);
        }
    }

    public void finishPrevious(String previousServer, String nextServer) {
        if (memory != null && !previousServer.isEmpty()) {
            memory.server(previousServer).forEach((dim, grid) -> {
                cache.finish(previousServer, dim, grid);
                saveBits(previousServer, dim, grid);
            });
            if (!previousServer.equals(nextServer)) { cache.retire(previousServer); memory.retire(previousServer); }
        }
    }

    public void saveIfDue(long tick) {
        if (memory != null && tick - lastSave >= settings.integer("save-ticks")) {
            if (!world.server().isEmpty()) memory.server(world.server()).forEach((dim, grid) -> {
                cache.flush(world.server(), dim, grid);
                saveBits(world.server(), dim, grid);
            });
            if (saving.isDone()) {
                try { saving.join(); } catch (RuntimeException ex) { log.accept("HunterBot SUMMARY_SAVE_FAILED " + ex.getMessage()); }
                saving = store.save(memory.snapshot());
            }
            lastSave = tick;
        }
    }

    private void saveBits(String server, HunterDimension dimension, HunterGrid grid) {
        if (HunterRouteReset.inProgress(server)) return;
        grid.bits().ifPresent(bits -> store.saveBits(server, dimension, bits).exceptionally(ex -> {
            log.accept("HunterBot BITS_SAVE_FAILED reason=" + ex.getMessage());
            return null;
        }));
    }

    @Override
    public CompletableFuture<HunterGridBits> loadBits(HunterDimension dimension) { return store.loadBits(world.server(), dimension); }

    public boolean ready(HunterDimension dimension, HunterGrid grid, int x, int z) { return cache.ready(world.server(), dimension, grid, x, z); }
    public HunterMemory memory() { return memory; }
    public CompletableFuture<HunterPilotState> loadPilotState() { return store.loadPilotState(world.server()); }
    public CompletableFuture<Void> savePilotState(HunterPilotState snapshot) { return store.savePilotState(world.server(), snapshot); }
    public CompletableFuture<Void> savePilotState(String server, HunterPilotState snapshot) { return store.savePilotState(server, snapshot); }
    public CompletableFuture<Void> save() { return store.save(memory.snapshot()); }
    public CompletableFuture<Void> save(HunterDimension dimension, long key) { return store.save(world.server(), dimension, key, grid(dimension).snapshot(key)); }

    public HunterGrid grid() { return memory == null || world.dimension() == null ? null : memory.server(world.server()).get(world.dimension()); }

    public HunterGrid grid(HunterDimension dim) { return memory == null ? null : memory.server(world.server()).get(dim); }

    public boolean regionReady(HunterDimension dim, double x, double z) {
        return cache.ready(world.server(), dim, grid(dim), (int) Math.floor(x / 16), (int) Math.floor(z / 16));
    }

    public boolean regionReadyPinned(HunterDimension dim, double x, double z) {
        return cache.readyPinned(world.server(), dim, grid(dim), (int) Math.floor(x / 16), (int) Math.floor(z / 16));
    }

    public void unpinRegions() { cache.unpin(); }

    public boolean loadAt(int x, int z) { return grid() != null && cache.ready(world.server(), world.dimension(), grid(), x, z); }

    @Override public CompletableFuture<HunterSelectionRegions.Data> selectionTrail(Set<Long> regionKeys, Set<String> ids) {
        return HunterSelectionRegions.read(store, world.server(), world.dimension(), regionKeys, ids);
    }

    @Override public CompletableFuture<Map<String, HunterTrailMap.Branch>> selectionBranches(List<String> ids) {
        Map<String, HunterTrailMap.Branch> resident = HunterRouteRegions.super.selectionBranches(ids).join();
        Set<String> missing = new HashSet<>(ids);
        missing.removeAll(resident.keySet());
        if (missing.isEmpty()) return CompletableFuture.completedFuture(resident);
        return savedSelection(missing).thenCompose(branches -> branches != null ? CompletableFuture.completedFuture(branches)
            : HunterSelectionCache.remember(world.server(), world.dimension(), store.selectionBranches(world.server(), world.dimension(), Set.copyOf(missing)))).thenApply(saved -> {
            Map<String, HunterTrailMap.Branch> merged = new HashMap<>(saved);
            merged.putAll(resident);
            return Map.copyOf(merged);
        });
    }

    @Override public CompletableFuture<Map<String, List<HunterLineBit>>> selectionBits(List<String> ids) {
        Map<String, List<HunterLineBit>> resident = HunterRouteRegions.super.selectionBits(ids).join();
        HunterGrid grid = grid();
        Set<String> missing = new HashSet<>(ids);
        missing.removeIf(id -> grid != null && grid.trailMap().branch(id) != null);
        if (missing.isEmpty()) return CompletableFuture.completedFuture(resident);
        HunterBitsScope.Scope scope = bitsScope(missing);
        return store.selectionBits(world.server(), world.dimension(), scope).thenApply(saved -> {
            Map<String, List<HunterLineBit>> merged = new HashMap<>(saved);
            resident.forEach((id, found) -> { if (!found.isEmpty()) merged.put(id, found); });
            return Map.copyOf(merged);
        });
    }

    private HunterBitsScope.Scope bitsScope(Set<String> ids) {
        String server = world.server();
        HunterDimension dimension = world.dimension();
        var atlas = HunterAtlasMaps.atlas(server, dimension);
        long now = System.currentTimeMillis();
        return HunterBitsScope.of(ids, id -> atlas.lineRegions(List.of(id)), id -> {
            var held = HunterSelectionCache.branches(server, dimension, List.of(id), now);
            return held == null ? null : held.get(id).owner();
        });
    }

    private CompletableFuture<Map<String, HunterTrailMap.Branch>> savedSelection(Set<String> ids) {
        String server = world.server();
        HunterDimension dimension = world.dimension();
        long started = System.nanoTime();
        var held = HunterSelectionCache.branches(server, dimension, ids, System.currentTimeMillis());
        if (held != null) {
            log.accept("HunterBot SELECTION_READ_CACHED ids=" + ids.size());
            return CompletableFuture.completedFuture(held);
        }
        Set<Long> regions = HunterAtlasMaps.atlas(server, dimension).lineRegions(ids);
        if (regions.isEmpty()) return CompletableFuture.completedFuture(null);
        return HunterSelectionRegions.read(store, server, dimension, regions, ids).thenApply(data -> {
            log.accept("HunterBot SELECTION_READ_REGIONS ids=" + ids.size() + " regions=" + regions.size() + " found=" + data.branches().size() + " readMs=" + (System.nanoTime() - started) / 1_000_000);
            if (!data.branches().keySet().containsAll(ids)) return null;
            HunterSelectionCache.put(server, dimension, data.branches(), System.currentTimeMillis());
            return data.branches();
        });
    }

    public CompletableFuture<HunterFrontier> savedFrontier(double x, double z, Set<String> excluded) {
        return store.frontier(world.server(), world.dimension(), x, z, Set.copyOf(excluded));
    }

    public void complete(HunterSegment segment) {
        store.complete(world.server(), world.dimension(), segment).exceptionally(ex -> {
            log.accept("HunterBot BRANCH_SAVE_FAILED reason=" + ex.getMessage());
            return null;
        });
    }

    @Override
    public void close() {
        if (memory != null) {
            if (!world.server().isEmpty()) memory.server(world.server()).forEach((dim, grid) -> {
                cache.finish(world.server(), dim, grid);
                saveBits(world.server(), dim, grid);
            });
            store.save(memory.snapshot());
        }
    }
}
