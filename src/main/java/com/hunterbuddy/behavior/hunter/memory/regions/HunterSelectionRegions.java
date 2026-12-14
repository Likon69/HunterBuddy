package com.hunterbuddy.behavior.hunter.memory.regions;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongPredicate;

public final class HunterSelectionRegions {
    public record Data(Map<String, HunterTrailMap.Branch> branches, List<HunterTrailMap.Junction> junctions, LongPredicate trail) {}

    private HunterSelectionRegions() {}

    public static CompletableFuture<Data> read(HunterMemoryStore store, String server, HunterDimension dimension, Set<Long> keys, Set<String> ids) {
        return load(store, server, dimension, keys).thenApply(snapshots -> combine(snapshots, ids));
    }

    private static CompletableFuture<List<HunterRegionSnapshot>> load(HunterMemoryStore store, String server, HunterDimension dimension, Iterable<Long> keys) {
        List<CompletableFuture<HunterRegionSnapshot>> loading = new ArrayList<>();
        for (long key : keys) loading.add(store.load(server, dimension, key).exceptionally(failure -> {
            HunterBuddyAddon.LOG.warn("HunterBot SELECTION_REGION_UNREADABLE key=" + HunterCell.x(key) + "," + HunterCell.z(key) + " reason=" + failure);
            return null;
        }));
        return CompletableFuture.allOf(loading.toArray(CompletableFuture[]::new)).thenApply(ignored -> loading.stream().map(CompletableFuture::join).toList());
    }

    public static CompletableFuture<Data> preview(HunterMemoryStore store, String server, HunterDimension dimension, Set<Long> keys, Set<String> ids) {
        List<Long> ordered = List.copyOf(keys);
        List<HunterRegionSnapshot> snapshots = new ArrayList<>();
        CompletableFuture<Void> pending = CompletableFuture.completedFuture(null);
        int batch = 16;
        for (int i = 0; i < ordered.size(); i += batch) {
            var group = ordered.subList(i, Math.min(i + batch, ordered.size()));
            pending = pending.thenCompose(ignored -> load(store, server, dimension, group).thenAccept(snapshots::addAll));
        }
        return pending.thenApply(ignored -> combine(snapshots, ids));
    }

    private static Data combine(List<HunterRegionSnapshot> snapshots, Set<String> ids) {
        Map<String, HunterTrailMap.Branch> branches = new HashMap<>();
        Map<String, HunterTrailMap.Junction> junctions = new HashMap<>();
        Map<Long, HunterRegion> regions = new HashMap<>();
        for (HunterRegionSnapshot snapshot : snapshots) {
            if (snapshot == null) continue;
            regions.put(HunterCell.key(snapshot.x(), snapshot.z()), snapshot.region());
            if (snapshot.trailMap() == null) continue;
            if (snapshot.trailMap().branches() != null) for (HunterTrailMap.Branch branch : snapshot.trailMap().branches()) {
                if (ids.contains(branch.id()) && branch.line().size() >= 2) branches.put(branch.id(), branch);
            }
            if (snapshot.trailMap().junctions() != null) for (HunterTrailMap.Junction junction : snapshot.trailMap().junctions()) junctions.put(junction.id(), junction);
        }
        LongPredicate trail = cell -> {
            HunterRegion region = regions.get(HunterRegion.key(HunterCell.x(cell), HunterCell.z(cell)));
            HunterCell known = region == null ? null : region.cell(HunterCell.x(cell), HunterCell.z(cell));
            return known != null && known.era().trail();
        };
        return new Data(Map.copyOf(branches), List.copyOf(junctions.values()), trail);
    }
}
