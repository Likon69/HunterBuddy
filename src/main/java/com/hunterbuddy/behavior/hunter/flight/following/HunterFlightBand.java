package com.hunterbuddy.behavior.hunter.flight.following;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

final class HunterFlightBand {
    private Geometry geometry;
    private long[] cached = new long[0];

    private record Geometry(HunterTrailMap.Branch branch, List<Long> line) {}

    long[] cells(HunterTrailMap map, List<Long> line) {
        Geometry next = new Geometry(map.branch(map.engaged()), List.copyOf(line));
        if (Objects.equals(geometry, next)) return cached;
        Set<Long> cells = new HashSet<>();
        if (next.branch() != null) {
            int half = Math.max(1, (int) Math.ceil(next.branch().width() / 2));
            for (long cell : next.line()) widen(cells, cell, half);
        }
        geometry = next;
        cached = cells.stream().mapToLong(Long::longValue).toArray();
        return cached;
    }

    private static void widen(Set<Long> cells, long cell, int half) {
        for (int dx = -half; dx <= half; dx++) for (int dz = -half; dz <= half; dz++) {
            cells.add(HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz));
        }
    }
}
