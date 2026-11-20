package com.hunterbuddy.behavior.hunter.trail.map;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class HunterMapIndex {
    private static final int REGION_CHUNKS = 32;
    private final Map<Long, Set<String>> regions = new HashMap<>();
    private final Map<Long, String> cells = new HashMap<>();
    private final Map<String, Set<Long>> memberships = new HashMap<>();

    Set<String> window(int x, int z, int radius) {
        Set<String> found = new HashSet<>();
        for (int rx = Math.floorDiv(x - radius, REGION_CHUNKS); rx <= Math.floorDiv(x + radius, REGION_CHUNKS); rx++) {
            for (int rz = Math.floorDiv(z - radius, REGION_CHUNKS); rz <= Math.floorDiv(z + radius, REGION_CHUNKS); rz++) {
                found.addAll(regions.getOrDefault(HunterCell.key(rx, rz), Set.of()));
            }
        }
        return found;
    }

    String owner(long cell) { return cells.get(cell); }

    void put(HunterTrailMap.Branch branch) {
        remove(branch);
        Set<Long> local = new HashSet<>();
        for (long cell : branch.line()) {
            cells.put(cell, branch.id());
            local.add(HunterRegion.key(HunterCell.x(cell), HunterCell.z(cell)));
        }
        local.forEach(region -> regions.computeIfAbsent(region, key -> new HashSet<>()).add(branch.id()));
        memberships.put(branch.id(), local);
    }

    void remove(HunterTrailMap.Branch branch) {
        Set<Long> local = memberships.remove(branch.id());
        if (local != null) for (long region : local) {
            Set<String> ids = regions.get(region);
            if (ids != null && ids.remove(branch.id()) && ids.isEmpty()) regions.remove(region);
        }
        for (long cell : branch.line()) cells.remove(cell, branch.id());
    }
}
