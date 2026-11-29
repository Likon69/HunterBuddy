package com.hunterbuddy.behavior.hunter.memory.regions;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterDiagnostics;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteReset;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

public final class HunterRegionCache {
    private final HunterMemoryStore store;
    private final HunterSettings settings;
    private final Consumer<String> log;
    private final Map<Address, CompletableFuture<HunterRegionSnapshot>> reads = new HashMap<>();
    private final Map<Address, Write> writes = new HashMap<>();
    private final Set<Address> failed = new HashSet<>();
    private final Set<Address> pinned = new HashSet<>();
    private final Map<String, Long> resetRevisions = new HashMap<>();

    public HunterRegionCache(HunterMemoryStore store, HunterSettings settings, Consumer<String> log) {
        this.store = store;
        this.settings = settings;
        this.log = log;
    }

    public boolean readyPinned(String server, HunterDimension dimension, HunterGrid grid, int x, int z) {
        pinned.add(new Address(server, dimension, HunterRegion.key(x, z)));
        return ready(server, dimension, grid, x, z);
    }

    public void unpin() { pinned.clear(); }

    public boolean ready(String server, HunterDimension dimension, HunterGrid grid, int x, int z) {
        if (!HunterRouteReset.beforePilotStateLoad(server).isDone()
            || resetRevisions.getOrDefault(server, 0L) != HunterRouteReset.revision(server)) return false;
        long key = HunterRegion.key(x, z);
        if (grid.regions().containsKey(key)) return true;
        Address address = new Address(server, dimension, key);
        if (failed.contains(address) || reads.containsKey(address) || reads.size() >= settings.integer("region-loads")
            || !pinned.contains(address) && grid.regions().size() + reads.keySet().stream().filter(item -> item.server().equals(server) && item.dimension() == dimension).count()
                >= settings.integer("resident-regions")) return false;
        reads.put(address, store.load(server, dimension, key));
        return false;
    }

    public void tick(HunterMemory memory, String server, HunterDimension dimension, int x, int z) {
        CompletableFuture<Void> reset = HunterRouteReset.beforePilotStateLoad(server);
        if (!reset.isDone()) { retire(server); return; }
        reset.join();
        long revision = HunterRouteReset.revision(server);
        if (resetRevisions.getOrDefault(server, 0L) != revision) {
            retire(server);
            memory.retire(server);
            resetRevisions.put(server, revision);
        }
        for (var entry : new ArrayList<>(reads.entrySet())) {
            if (!entry.getValue().isDone()) continue;
            Address address = entry.getKey();
            HunterGrid grid = memory.server(address.server()).get(address.dimension());
            try {
                HunterRegionSnapshot snapshot = entry.getValue().join();
                if (snapshot == null) grid.region(HunterCell.x(address.key()) * 32, HunterCell.z(address.key()) * 32);
                else grid.install(snapshot);
            } catch (RuntimeException ex) {
                failed.add(address);
                log.accept("HunterBot REGION_LOAD_DROPPED " + address + " reason=" + ex.getMessage());
            }
            reads.remove(address);
        }
        for (var entry : new ArrayList<>(writes.entrySet())) {
            if (!entry.getValue().future().isDone()) continue;
            Address address = entry.getKey();
            try {
                entry.getValue().future().join();
                HunterRegion region = memory.server(address.server()).get(address.dimension()).regions().get(address.key());
                if (region != null) region.changes().noteSavedRevision(entry.getValue().revision());
            } catch (RuntimeException ex) { log.accept("HunterBot REGION_SAVE_FAILED " + address + " reason=" + ex.getMessage()); }
            writes.remove(address);
        }
        HunterGrid grid = memory.server(server).get(dimension);
        int regionX = Math.floorDiv(x, 32);
        int regionZ = Math.floorDiv(z, 32);
        var farthest = grid.regions().entrySet().stream().filter(entry -> !pinned.contains(new Address(server, dimension, entry.getKey())))
            .filter(entry -> Math.abs(entry.getValue().x() - regionX) > 2
            || Math.abs(entry.getValue().z() - regionZ) > 2 || grid.regions().size() >= settings.integer("resident-regions")
                && (Math.abs(entry.getValue().x() - regionX) > 1 || Math.abs(entry.getValue().z() - regionZ) > 1))
            .sorted(Comparator.comparingDouble((Map.Entry<Long, HunterRegion> entry) ->
                Math.hypot(entry.getValue().x() - regionX, entry.getValue().z() - regionZ)).reversed()).toList();
        for (var entry : farthest) {
            Address address = new Address(server, dimension, entry.getKey());
            if (entry.getValue().changes().savedRevision() == entry.getValue().changes().revision() && !writes.containsKey(address)) {
                grid.evict(entry.getKey());
                if (HunterDiagnostics.on()) log.accept("HunterBot REGION_EVICTED region=" + entry.getValue().x() + "," + entry.getValue().z() + " dim=" + dimension + " resident=" + grid.regions().size());
            }
            else save(server, dimension, grid, entry.getKey());
        }
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) ready(server, dimension, grid, (regionX + dx) * 32, (regionZ + dz) * 32);
    }

    public void flush(String server, HunterDimension dimension, HunterGrid grid) {
        for (long key : grid.regions().keySet()) save(server, dimension, grid, key);
    }

    private void save(String server, HunterDimension dimension, HunterGrid grid, long key) {
        if (HunterRouteReset.inProgress(server) || resetRevisions.getOrDefault(server, 0L) != HunterRouteReset.revision(server)) return;
        Address address = new Address(server, dimension, key);
        HunterRegion region = grid.regions().get(key);
        if (writes.containsKey(address) || writes.size() >= settings.integer("region-loads") || region.changes().savedRevision() == region.changes().revision()) return;
        writes.put(address, new Write(region.changes().revision(), store.save(server, dimension, key, grid.snapshot(key))));
    }

    public void finish(String server, HunterDimension dimension, HunterGrid grid) {
        if (HunterRouteReset.inProgress(server) || resetRevisions.getOrDefault(server, 0L) != HunterRouteReset.revision(server)) return;
        for (long key : grid.regions().keySet()) {
            HunterRegion region = grid.regions().get(key);
            if (region.changes().savedRevision() != region.changes().revision()) store.save(server, dimension, key, grid.snapshot(key));
        }
    }

    public void retire(String server) {
        reads.keySet().removeIf(address -> address.server().equals(server));
        writes.keySet().removeIf(address -> address.server().equals(server));
        failed.removeIf(address -> address.server().equals(server));
    }

    private record Address(String server, HunterDimension dimension, long key) {}
    private record Write(long revision, CompletableFuture<Void> future) {}
}
