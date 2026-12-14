package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongPredicate;

public record HunterSelectionGrouping(int detailMargin, LongPredicate trail) {
    private static final int SEARCH_RADIUS = HunterSelectionCorridor.reach(0);

    public List<String> distinct(List<String> ids, Map<String, HunterTrailMap.Branch> paths) {
        Map<Long, List<List<Long>>> ends = new HashMap<>();
        Map<Long, List<List<Long>>> nearby = new HashMap<>();
        Set<String> duplicates = new HashSet<>();
        List<HunterTrailMap.Branch> ordered = new ArrayList<>(paths.values());
        ordered.sort(Comparator.comparingInt((HunterTrailMap.Branch branch) -> branch.line().size()).reversed()
            .thenComparing(HunterTrailMap.Branch::id));
        for (var branch : ordered) {
            List<Long> line = branch.line();
            if (matches(ends, line) || matches(ends, line.reversed()) || covered(nearby, line)) {
                duplicates.add(branch.id());
                continue;
            }
            Set<Long> tiles = new HashSet<>();
            for (long cell : line) tiles.add(HunterRegion.key(HunterCell.x(cell), HunterCell.z(cell)));
            for (long tile : tiles) nearby.computeIfAbsent(tile, key -> new ArrayList<>()).add(line);
            ends.computeIfAbsent(line.getFirst(), key -> new ArrayList<>()).add(line);
            ends.computeIfAbsent(line.getLast(), key -> new ArrayList<>()).add(line.reversed());
        }
        return ids.stream().filter(id -> !duplicates.contains(id)).toList();
    }

    private boolean matches(Map<Long, List<List<Long>>> ends, List<Long> line) {
        for (List<Long> other : ends.getOrDefault(line.getFirst(), List.of())) {
            if (samePath(line, other)) return true;
        }
        return false;
    }

    private boolean samePath(List<Long> line, List<Long> other) {
        if (HunterFrontPath.cellsApart(line.getLast(), other.getLast()) > detailMargin) return false;
        if (HunterFrontPath.cellsApart(line.getFirst(), line.getLast()) <= detailMargin) return line.equals(other);
        for (int i = 1; i < other.size(); i++) {
            int at = (int) Math.round((double) i * (line.size() - 1) / (other.size() - 1));
            if (HunterFrontPath.cellsApart(line.get(at), other.get(i)) > detailMargin) return false;
        }
        return true;
    }

    private boolean covered(Map<Long, List<List<Long>>> nearby, List<Long> line) {
        long start = line.getFirst();
        if (HunterFrontPath.cellsApart(start, line.getLast()) <= detailMargin || !trail.test(start)) return false;
        int x = HunterCell.x(start), z = HunterCell.z(start);
        long min = HunterRegion.key(x - SEARCH_RADIUS, z - SEARCH_RADIUS);
        long max = HunterRegion.key(x + SEARCH_RADIUS, z + SEARCH_RADIUS);
        for (int tx = HunterCell.x(min); tx <= HunterCell.x(max); tx++) {
            for (int tz = HunterCell.z(min); tz <= HunterCell.z(max); tz++) {
                for (List<Long> axis : nearby.getOrDefault(HunterCell.key(tx, tz), List.of())) {
                    if (insideBand(line, axis)) return true;
                }
            }
        }
        return false;
    }

    private boolean insideBand(List<Long> line, List<Long> axis) {
        if (line.size() >= axis.size()) return false;
        long start = line.getFirst(), end = line.getLast();
        if (start == axis.getFirst() || start == axis.getLast() || end == axis.getFirst() || end == axis.getLast()) return false;
        int first = HunterSelectionPlan.nearest(axis, start);
        if (HunterFrontPath.cellsApart(start, axis.get(first)) > SEARCH_RADIUS) return false;
        int last = HunterSelectionPlan.nearest(axis, end);
        int span = Math.abs(last - first);
        if (span == 0 || Math.abs(span - (line.size() - 1)) > detailMargin) return false;
        int tail = Math.min(detailMargin, span);
        int step = Integer.signum(last - first) * tail;
        if (!aligned(start, line.get(tail), axis.get(first), axis.get(first + step))
            || !aligned(end, line.get(line.size() - 1 - tail), axis.get(last), axis.get(last - step))) return false;
        int steps = Math.max(span, line.size() - 1);
        for (int i = 0; i <= steps; i++) {
            double fraction = (double) i / steps;
            int at = first + (int) Math.round((last - first) * fraction);
            long cell = line.get((int) Math.round((line.size() - 1) * fraction));
            if (!insideSection(axis, at, cell)) return false;
        }
        return true;
    }

    private static boolean aligned(long point, long next, long center, long along) {
        int dx = HunterCell.x(next) - HunterCell.x(point), dz = HunterCell.z(next) - HunterCell.z(point);
        int ax = HunterCell.x(along) - HunterCell.x(center), az = HunterCell.z(along) - HunterCell.z(center);
        return dx * ax + dz * az > Math.abs(dx * az - dz * ax);
    }

    private boolean insideSection(List<Long> axis, int at, long cell) {
        long center = axis.get(at);
        int distance = HunterFrontPath.cellsApart(center, cell);
        if (distance > SEARCH_RADIUS || !trail.test(center)) return false;
        if (distance == 0) return true;
        int x = HunterCell.x(center), z = HunterCell.z(center);
        int dx = HunterCell.x(cell) - x, dz = HunterCell.z(cell) - z;
        long before = axis.get(Math.max(0, at - detailMargin));
        long after = axis.get(Math.min(axis.size() - 1, at + detailMargin));
        int ax = HunterCell.x(after) - HunterCell.x(before), az = HunterCell.z(after) - HunterCell.z(before);
        if (ax == 0 && az == 0 || Math.abs(dx * ax + dz * az) > Math.abs(dx * az - dz * ax)) return false;
        for (int step = 1; step <= distance; step++) {
            int ox = (int) Math.round((double) dx * step / distance);
            int oz = (int) Math.round((double) dz * step / distance);
            if (!trail.test(HunterCell.key(x + ox, z + oz)) || !trail.test(HunterCell.key(x - ox, z - oz))) return false;
        }
        return true;
    }
}
