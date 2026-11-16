package com.hunterbuddy.behavior.hunter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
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

    HunterFrontSection(HunterFrontPath.Terrain terrain, long player, Map<Long, Long> parents, Map<Long, Integer> depths, Double heading) {
        this.terrain = terrain;
        this.player = player;
        this.heading = heading;
        this.parents = Map.copyOf(parents);
        this.depths = Map.copyOf(depths);
    }

    Integer depth(long cell) { return depths.get(cell); }

    Target center(long selected, long layerCell, LongPredicate usable) {
        Integer depth = depths.get(layerCell);
        if (depth == null || !depth.equals(depths.get(selected)) || !terrain.trail(selected) || !ahead(selected)) return null;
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
        Long target = section.stream().filter(usable::test).min(Comparator
            .comparingDouble((Long cell) -> Math.hypot(HunterCell.x(cell) - (double) originX - meanX,
                HunterCell.z(cell) - (double) originZ - meanZ)).thenComparingLong(Long::longValue)).orElse(null);
        if (target == null) return null;
        List<Long> path = pathTo(target);
        if (path.isEmpty()) return null;
        return new Target(target, path, section.size(), HunterCell.x(target) - (double) originX - meanX,
            HunterCell.z(target) - (double) originZ - meanZ);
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
