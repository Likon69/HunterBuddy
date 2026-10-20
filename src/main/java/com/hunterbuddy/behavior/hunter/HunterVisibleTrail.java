package com.hunterbuddy.behavior.hunter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HunterVisibleTrail {
    private final HunterGrid grid;
    private final HunterDimension dimension;
    private final HunterNavigation navigation;
    private final HunterTuning tuning;
    private final HunterHighways highways = new HunterHighways();
    private final Map<Long, ChunkEra> eras = new HashMap<>();
    private final Map<Long, Boolean> trails = new HashMap<>();
    private final Map<Long, Long> parents = new HashMap<>();
    private final double playerX;
    private final double playerZ;
    private final int x;
    private final int z;
    private final int radius;
    private final double heading;
    private final Long anchor;
    private final Long target;
    private final boolean zone;
    private final List<HunterTrailBranch> branches;
    private final HunterTrailBranch chosen;

    public HunterVisibleTrail(HunterGrid grid, HunterDimension dimension, HunterNavigation navigation,
                              double playerX, double playerZ, double heading, int radius, HunterTuning tuning, int follow) {
        this.grid = grid;
        this.dimension = dimension;
        this.navigation = navigation;
        this.playerX = playerX / 16;
        this.playerZ = playerZ / 16;
        this.x = (int) Math.floor(this.playerX);
        this.z = (int) Math.floor(this.playerZ);
        this.heading = heading;
        this.radius = radius;
        this.tuning = tuning;
        anchor = findAnchor();
        if (anchor == null) {
            target = null;
            zone = false;
            branches = List.of();
            chosen = null;
            return;
        }
        Map<Long, Integer> ahead = walk(true);
        double dx = HunterCell.x(anchor) + .5 - this.playerX;
        double dz = HunterCell.z(anchor) + .5 - this.playerZ;
        if (dx * Math.cos(heading) + dz * Math.sin(heading) < -1e-9) ahead.remove(anchor);
        branches = findBranches(ahead);
        chosen = branches.stream().min(Comparator.comparingDouble(branch ->
            Math.abs(Math.IEEEremainder(branch.heading() - heading, 2 * Math.PI)))).orElse(null);
        Long reference = chosen == null ? ahead.keySet().stream().filter(key -> !visited(key))
            .max(Comparator.comparingInt(key -> ahead.get(key))).orElse(null) : chosen.cell();
        if (chosen == null && reference != null && distance(reference) < 2) reference = null;
        target = reference == null ? null : findTarget(reference, ahead, follow);
        zone = surrounds(walk(false).keySet());
    }

    public Long anchor() { return anchor; }
    public Long target() { return target; }
    public boolean zone() { return zone; }
    public boolean lost() { return anchor == null || target == null; }
    public List<HunterTrailBranch> otherBranches() { return branches.stream().filter(branch -> !branch.equals(chosen)).toList(); }

    private Long findAnchor() {
        Long nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            if (dx * dx + dz * dz > radius * radius) continue;
            long cell = HunterCell.key(x + dx, z + dz);
            if (!trail(cell)) continue;
            double distance = distance(cell);
            if (distance < best) {
                nearest = cell;
                best = distance;
            }
        }
        return nearest;
    }

    private Map<Long, Integer> walk(boolean forward) {
        Map<Long, Integer> depths = new LinkedHashMap<>();
        ArrayDeque<Long> pending = new ArrayDeque<>();
        depths.put(anchor, 0);
        pending.add(anchor);
        while (!pending.isEmpty()) {
            long cell = pending.removeFirst();
            for (long neighbor : neighbors(cell)) {
                if (depths.containsKey(neighbor) || !inView(neighbor) || !trail(neighbor)) continue;
                double dx = HunterCell.x(neighbor) + .5 - playerX;
                double dz = HunterCell.z(neighbor) + .5 - playerZ;
                if (forward && dx * Math.cos(heading) + dz * Math.sin(heading) < -1e-9) continue;
                depths.put(neighbor, depths.get(cell) + 1);
                if (forward) parents.put(neighbor, cell);
                pending.addLast(neighbor);
            }
        }
        return depths;
    }

    private List<HunterTrailBranch> findBranches(Map<Long, Integer> depths) {
        Set<Long> edge = new LinkedHashSet<>();
        for (long cell : depths.keySet()) if (border(cell) && !visited(cell)) edge.add(cell);
        List<HunterTrailBranch> result = new ArrayList<>();
        for (Set<Long> group : groups(edge)) {
            long cell = group.stream().max(Comparator.comparingInt(key -> depths.get(key))).orElseThrow();
            result.add(new HunterTrailBranch(cell, direction(cell)));
        }
        return List.copyOf(result);
    }

    private long findTarget(long reference, Map<Long, Integer> depths, int follow) {
        long point = reference;
        while (depths.get(point) > follow) point = parents.get(point);
        while (true) {
            int depth = depths.get(point);
            Set<Long> level = new LinkedHashSet<>();
            for (long cell : depths.keySet()) if (depths.get(cell) == depth) level.add(cell);
            long center = middle(component(point, level));
            if (reachable(center) || depth <= 1) return center;
            point = parents.get(point);
        }
    }

    private boolean reachable(long cell) {
        double dx = HunterCell.x(cell) + .5 - playerX;
        double dz = HunterCell.z(cell) + .5 - playerZ;
        int samples = Math.max(1, (int) Math.ceil(Math.hypot(dx, dz) * 2));
        for (int i = 1; i <= samples; i++) {
            int cx = (int) Math.floor(playerX + dx * i / samples);
            int cz = (int) Math.floor(playerZ + dz * i / samples);
            if ((cx != x || cz != z) && !trail(HunterCell.key(cx, cz))) return false;
        }
        return true;
    }

    private boolean surrounds(Set<Long> connected) {
        int sectors = 0;
        for (long cell : connected) {
            if (!border(cell)) continue;
            double angle = direction(cell);
            int sector = (int) Math.floor((angle + 2 * Math.PI) / (Math.PI / 4)) & 7;
            sectors |= 1 << sector;
        }
        return sectors == 255;
    }

    private boolean border(long cell) {
        if (Math.hypot(HunterCell.x(cell) - x, HunterCell.z(cell) - z) >= radius - 1) return true;
        return neighbors(cell).stream().anyMatch(key -> era(key) == ChunkEra.UNSEEN);
    }

    private boolean inView(long cell) { return Math.hypot(HunterCell.x(cell) - x, HunterCell.z(cell) - z) <= radius; }
    private boolean visited(long cell) { return grid != null && HunterExploration.visited(grid, cell); }
    private double distance(long cell) { return Math.hypot(HunterCell.x(cell) + .5 - playerX, HunterCell.z(cell) + .5 - playerZ); }
    private double direction(long cell) { return Math.atan2(HunterCell.z(cell) + .5 - playerZ, HunterCell.x(cell) + .5 - playerX); }
    private ChunkEra era(long cell) { return eras.computeIfAbsent(cell, key -> navigation.era(grid, dimension, HunterCell.x(key), HunterCell.z(key))); }
    private boolean trail(long cell) {
        return trails.computeIfAbsent(cell, key -> era(key).trail()
            && highways.distance(dimension, key) > tuning.highwayTolerance());
    }

    private static long middle(Set<Long> cells) {
        double x = cells.stream().mapToInt(HunterCell::x).average().orElseThrow();
        double z = cells.stream().mapToInt(HunterCell::z).average().orElseThrow();
        return cells.stream().min(Comparator.comparingDouble(cell -> Math.hypot(HunterCell.x(cell) - x, HunterCell.z(cell) - z))).orElseThrow();
    }

    private static List<Long> neighbors(long cell) {
        List<Long> result = new ArrayList<>(8);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx != 0 || dz != 0) result.add(HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz));
        }
        return result;
    }

    private static Set<Long> component(long seed, Set<Long> cells) {
        Set<Long> result = new LinkedHashSet<>();
        ArrayDeque<Long> pending = new ArrayDeque<>();
        result.add(seed);
        pending.add(seed);
        while (!pending.isEmpty()) for (long neighbor : neighbors(pending.removeFirst())) {
            if (cells.contains(neighbor) && result.add(neighbor)) pending.addLast(neighbor);
        }
        return result;
    }

    public static List<Set<Long>> groups(Set<Long> cells) {
        Set<Long> remaining = new LinkedHashSet<>(cells);
        List<Set<Long>> result = new ArrayList<>();
        while (!remaining.isEmpty()) {
            Set<Long> group = component(remaining.iterator().next(), remaining);
            remaining.removeAll(group);
            result.add(group);
        }
        return result;
    }
}
