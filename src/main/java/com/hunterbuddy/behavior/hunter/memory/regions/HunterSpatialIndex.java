package com.hunterbuddy.behavior.hunter.memory.regions;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HunterSpatialIndex<T> {
    private final Map<Long, Map<String, T>> buckets = new HashMap<>();
    private final Map<String, Set<Long>> locations = new HashMap<>();

    public void put(String id, int minX, int minZ, int maxX, int maxZ, T value) {
        remove(id);
        Set<Long> keys = new HashSet<>();
        for (int x = Math.floorDiv(minX, 32); x <= Math.floorDiv(maxX, 32); x++) {
            for (int z = Math.floorDiv(minZ, 32); z <= Math.floorDiv(maxZ, 32); z++) {
                long key = HunterCell.key(x, z);
                buckets.computeIfAbsent(key, ignored -> new HashMap<>()).put(id, value);
                keys.add(key);
            }
        }
        locations.put(id, keys);
    }

    public void remove(String id) {
        Set<Long> keys = locations.remove(id);
        if (keys == null) return;
        for (long key : keys) {
            Map<String, T> bucket = buckets.get(key);
            bucket.remove(id);
            if (bucket.isEmpty()) buckets.remove(key);
        }
    }

    public List<T> query(int minX, int minZ, int maxX, int maxZ) {
        Map<String, T> selected = new HashMap<>();
        int fromX = Math.floorDiv(minX, 32), toX = Math.floorDiv(maxX, 32);
        int fromZ = Math.floorDiv(minZ, 32), toZ = Math.floorDiv(maxZ, 32);
        if (toX < fromX || toZ < fromZ) return new ArrayList<>();
        long cells = ((long) toX - fromX + 1) * ((long) toZ - fromZ + 1);
        if (cells > buckets.size()) {
            for (Map.Entry<Long, Map<String, T>> entry : buckets.entrySet()) {
                int x = HunterCell.x(entry.getKey()), z = HunterCell.z(entry.getKey());
                if (x >= fromX && x <= toX && z >= fromZ && z <= toZ) selected.putAll(entry.getValue());
            }
        } else {
            for (int x = fromX; x <= toX; x++) {
                for (int z = fromZ; z <= toZ; z++) {
                    Map<String, T> bucket = buckets.get(HunterCell.key(x, z));
                    if (bucket != null) selected.putAll(bucket);
                }
            }
        }
        return new ArrayList<>(selected.values());
    }
}
