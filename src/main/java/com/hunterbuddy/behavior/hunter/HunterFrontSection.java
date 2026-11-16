package com.hunterbuddy.behavior.hunter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongPredicate;

final class HunterFrontSection {
    record Target(long cell, List<Long> path, int size, double dx, double dz) {}

    private final HunterFrontPath.Terrain terrain;
    private final long player;
    private final Double heading;
    private final Map<Long, Long> parents;
    private final Map<Long, Integer> depths;
    private final Map<Long, Cut> cuts = new HashMap<>();
    private final Map<Long, Target> targets = new HashMap<>();

    private record Cut(Set<Long> cells, int depth, int originX, int originZ, double meanX, double meanZ) {}

    HunterFrontSection(HunterFrontPath.Terrain terrain, long player, Map<Long, Long> parents, Map<Long, Integer> depths, Double heading) {
        this.terrain = terrain;
        this.player = player;
        this.heading = heading;
        this.parents = parents;
        this.depths = depths;
    }

    Integer depth(long cell) { return depths.get(cell); }

    Target center(long selected, long layerCell, LongPredicate usable, Long previous, Integer previousDepth) {
        Integer depth = depths.get(layerCell);
        if (depth == null || !depth.equals(depths.get(selected)) || !terrain.trail(selected) || !ahead(selected)) return null;
        Cut cut = cuts.get(selected);
        if (cut == null) cut = cut(selected, depth);
        Long target;
        if (previous != null && previousDepth != null && cut.depth() == previousDepth && cut.cells().contains(previous) && usable.test(previous)) target = previous;
        else {
            Cut section = cut;
            target = section.cells().stream().filter(usable::test).min(Comparator
                .comparingDouble((Long cell) -> Math.hypot(HunterCell.x(cell) - (double) section.originX() - section.meanX(),
                    HunterCell.z(cell) - (double) section.originZ() - section.meanZ())).thenComparingLong(Long::longValue)).orElse(null);
        }
        if (target == null) return null;
        Target cached = targets.get(target);
        if (cached != null) return cached;
        List<Long> path = pathTo(target);
        if (path.isEmpty()) return null;
        Target centered = new Target(target, path, cut.cells().size(), HunterCell.x(target) - (double) cut.originX() - cut.meanX(),
            HunterCell.z(target) - (double) cut.originZ() - cut.meanZ());
        targets.put(target, centered);
        return centered;
    }

    private Cut cut(long selected, Integer depth) {
        Set<Long> section = new LinkedHashSet<>();
        Deque<Long> pending = new ArrayDeque<>();
        section.add(selected);
        pending.add(selected);
        while (!pending.isEmpty()) {
            long at = pending.removeFirst();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                long next = HunterCell.key(HunterCell.x(at) + dx, HunterCell.z(at) + dz);
                if (section.contains(next) || !depth.equals(depths.get(next)) || !terrain.trail(next) || !ahead(next) || !terrain.step(at, next)) continue;
                section.add(next);
                pending.addLast(next);
            }
        }
        int originX = HunterCell.x(selected);
        int originZ = HunterCell.z(selected);
        double meanX = section.stream().mapToDouble(cell -> (double) HunterCell.x(cell) - originX).average().orElseThrow();
        double meanZ = section.stream().mapToDouble(cell -> (double) HunterCell.z(cell) - originZ).average().orElseThrow();
        Cut cut = new Cut(section, depth, originX, originZ, meanX, meanZ);
        for (long cell : section) cuts.put(cell, cut);
        return cut;
    }

    private boolean ahead(long cell) {
        if (heading == null || !Double.isFinite(heading)) return false;
        if (cell == player) return true;
        double angle = Math.atan2(HunterCell.z(cell) - HunterCell.z(player), HunterCell.x(cell) - HunterCell.x(player)) - heading;
        return Math.abs(Math.atan2(Math.sin(angle), Math.cos(angle))) <= Math.PI / 2;
    }

    private List<Long> pathTo(long target) {
        List<Long> path = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (long at = target; at != player;) {
            Long from = parents.get(at);
            if (from == null || !seen.add(at)) return List.of();
            path.add(at);
            at = from;
        }
        if (path.isEmpty()) path.add(player);
        return List.copyOf(path.reversed());
    }
}
