package com.hunterbuddy.behavior.hunter.memory.regions;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public final class HunterSelectionCache {
    static final long LIFETIME_MS = 10 * 60 * 1000L;

    private record Held(HunterTrailMap.Branch branch, long atMs) {}

    private static final Map<String, Held> HELD = new ConcurrentHashMap<>();

    private HunterSelectionCache() {}

    public static void put(String server, HunterDimension dimension, Map<String, HunterTrailMap.Branch> branches, long nowMs) {
        HELD.values().removeIf(held -> nowMs - held.atMs() > LIFETIME_MS);
        branches.forEach((id, branch) -> HELD.put(key(server, dimension, id), new Held(branch, nowMs)));
    }

    public static CompletableFuture<Map<String, HunterTrailMap.Branch>> remember(String server, HunterDimension dimension, CompletableFuture<Map<String, HunterTrailMap.Branch>> reading) {
        return reading.thenApply(found -> {
            put(server, dimension, found, System.currentTimeMillis());
            return found;
        });
    }

    public static Map<String, HunterTrailMap.Branch> branches(String server, HunterDimension dimension, Collection<String> ids, long nowMs) {
        Map<String, HunterTrailMap.Branch> found = new HashMap<>();
        for (String id : ids) {
            Held held = HELD.get(key(server, dimension, id));
            if (held == null || nowMs - held.atMs() > LIFETIME_MS) return null;
            found.put(id, held.branch());
        }
        return Map.copyOf(found);
    }

    private static String key(String server, HunterDimension dimension, String id) { return server + "|" + dimension.name() + "|" + id; }
}
