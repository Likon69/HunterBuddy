package com.hunterbuddy.behavior.hunter;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

final class HunterFlightBand {
    private Geometry geometry;
    private long[] cached = new long[0];

    private record Geometry(HunterTrailMap.Branch branch, HunterViewEnd tip, List<Long> extension) {}

    long[] cells(HunterTrailMap map, List<Long> extension) {
        Geometry next = new Geometry(map.branch(map.engaged()), map.prediction(), List.copyOf(extension));
        if (Objects.equals(geometry, next)) return cached;
        Set<Long> cells = new HashSet<>();
        if (next.branch() != null) {
            int half = Math.max(1, (int) Math.ceil(next.branch().width() / 2));
            for (long cell : next.branch().line()) widen(cells, cell, half);
            for (int i = 1; i < extension.size(); i++) extend(cells, extension.get(i - 1), extension.get(i), half);
        }
        geometry = next;
        cached = cells.stream().mapToLong(Long::longValue).toArray();
        return cached;
    }

    private static void extend(Set<Long> cells, long from, long to, int half) {
        int dx = HunterCell.x(to) - HunterCell.x(from);
        int dz = HunterCell.z(to) - HunterCell.z(from);
        int samples = Math.max(1, Math.max(Math.abs(dx), Math.abs(dz)));
        for (int sample = 0; sample <= samples; sample++) {
            double fraction = (double) sample / samples;
            long cell = HunterCell.key(HunterCell.x(from) + (int) Math.round(dx * fraction),
                HunterCell.z(from) + (int) Math.round(dz * fraction));
            widen(cells, cell, half);
        }
    }

    private static void widen(Set<Long> cells, long cell, int half) {
        for (int dx = -half; dx <= half; dx++) for (int dz = -half; dz <= half; dz++) {
            cells.add(HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz));
        }
    }
}
