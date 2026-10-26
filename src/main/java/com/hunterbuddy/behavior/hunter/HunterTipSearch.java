package com.hunterbuddy.behavior.hunter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class HunterTipSearch {
    private static final int MAX_REACH_CHUNKS = 64;
    private static final int MAX_SEARCH_CELLS = 8192;
    private static final int MIN_LEAF_DEPTH = 8;
    private static final double FORWARD_ANGLE = Math.toRadians(100);
    private final HunterTrailMap.View view;
    private final List<Long> line;
    private final Set<Long> excluded;
    private final double tangent;
    private final int leafDepth;
    private final double splitWidth;

    record Result(List<Long> path, int depth, boolean trailAhead, boolean open, long split, List<List<Long>> exits) {}
    private record Leaf(long cell, List<Long> path, int depth) {}

    HunterTipSearch(HunterTrailMap.View view, List<Long> line, Set<Long> excluded, double width) {
        this.view = view;
        this.line = line;
        this.excluded = new HashSet<>(excluded);
        this.excluded.addAll(line);
        tangent = HunterPolyline.tangent(line);
        leafDepth = Math.max(MIN_LEAF_DEPTH, 2 * HunterTipReader.lobeReach(width));
        splitWidth = Math.max(1, width * 2);
    }

    Result read() {
        long cap = line.getLast();
        ArrayDeque<Long> queue = new ArrayDeque<>();
        Map<Long, Long> parent = new HashMap<>();
        Map<Long, Integer> depth = new HashMap<>();
        Map<Long, List<Long>> children = new HashMap<>();
        Set<Long> unknown = new HashSet<>();
        Set<Long> visited = new HashSet<>(excluded);
        queue.add(cap);
        depth.put(cap, 0);
        boolean open = false;
        while (!queue.isEmpty() && visited.size() < MAX_SEARCH_CELLS + excluded.size()) {
            long from = queue.removeFirst();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                long cell = HunterCell.key(HunterCell.x(from) + dx, HunterCell.z(from) + dz);
                if (!forward(cap, cell) || !view.exclusions().allowedStep(from, cell)) continue;
                HunterCellKnowledge knowledge = view.knowledge(cell);
                if (!knowledge.trail()) {
                    if (!knowledge.fresh()) open = true;
                    if (knowledge.open()) unknown.add(from);
                    continue;
                }
                if (!visited.add(cell)) continue;
                parent.put(cell, from);
                depth.put(cell, depth.get(from) + 1);
                children.computeIfAbsent(from, key -> new ArrayList<>()).add(cell);
                queue.addLast(cell);
            }
        }
        open |= !queue.isEmpty();
        List<Leaf> leaves = new ArrayList<>();
        for (long cell : depth.keySet()) {
            if (cell == cap || children.containsKey(cell)) continue;
            int distance = depth.get(cell);
            if (distance < leafDepth && !unknown.contains(cell)) continue;
            leaves.add(new Leaf(cell, path(cap, cell, parent), distance));
        }
        if (leaves.isEmpty()) {
            long deepest = depth.keySet().stream().max((a, b) -> Integer.compare(depth.get(a), depth.get(b))).orElse(cap);
            return new Result(simplified(cap, path(cap, deepest, parent)), depth.getOrDefault(deepest, 0), deepest != cap, open, cap, List.of());
        }
        List<List<Leaf>> groups = groups(leaves);
        if (groups.size() < 2) {
            Leaf deepest = leaves.stream().max((a, b) -> compare(a, b)).orElseThrow();
            return new Result(simplified(cap, deepest.path()), deepest.depth(), true, open, cap, List.of());
        }
        List<Leaf> representatives = new ArrayList<>();
        for (List<Leaf> group : groups) {
            Leaf candidate = group.stream().max(this::compare).orElseThrow();
            if (representatives.isEmpty() || representatives.stream().allMatch(existing -> separated(existing, candidate))) representatives.add(candidate);
        }
        if (representatives.size() < 2) {
            Leaf deepest = leaves.stream().max(this::compare).orElseThrow();
            return new Result(simplified(cap, deepest.path()), deepest.depth(), true, open, cap, List.of());
        }
        int common = commonPrefix(representatives);
        long split = common == 0 ? cap : representatives.getFirst().path().get(common - 1);
        List<List<Long>> exits = new ArrayList<>();
        for (Leaf leaf : representatives) {
            List<Long> branch = common == 0 ? new ArrayList<>(List.of(cap)) : new ArrayList<>(leaf.path().subList(common - 1, leaf.path().size()));
            if (common == 0) branch.addAll(leaf.path());
            if (branch.size() > 1) exits.add(List.copyOf(branch));
        }
        List<Long> approach = common == 0 ? List.of() : representatives.getFirst().path().subList(0, common);
        return new Result(simplified(cap, approach), common - 1, true, open, split, List.copyOf(exits));
    }

    private List<List<Leaf>> groups(List<Leaf> leaves) {
        List<List<Leaf>> groups = new ArrayList<>();
        for (Leaf leaf : leaves) {
            List<Leaf> match = groups.stream().filter(group -> group.stream().allMatch(member ->
                HunterPolyline.distance(member.cell(), leaf.cell()) <= splitWidth)).findFirst().orElse(null);
            if (match == null) { match = new ArrayList<>(); groups.add(match); }
            match.add(leaf);
        }
        groups.sort((first, second) -> compare(
            second.stream().max(this::compare).orElseThrow(),
            first.stream().max(this::compare).orElseThrow()));
        return groups;
    }

    private int compare(Leaf a, Leaf b) {
        int distance = Integer.compare(a.depth(), b.depth());
        if (distance != 0) return distance;
        return Double.compare(alignment(b.cell()), alignment(a.cell()));
    }

    private double alignment(long cell) {
        double dx = HunterCell.x(cell) - HunterCell.x(line.getLast());
        double dz = HunterCell.z(cell) - HunterCell.z(line.getLast());
        double distance = Math.hypot(dx, dz);
        return distance == 0 ? 1 : (dx * Math.cos(tangent) + dz * Math.sin(tangent)) / distance;
    }

    private int commonPrefix(List<Leaf> leaves) {
        int common = leaves.stream().mapToInt(leaf -> leaf.path().size()).min().orElse(0);
        int index = 0;
        while (index < common) {
            long cell = leaves.getFirst().path().get(index);
            int at = index;
            if (leaves.stream().anyMatch(leaf -> leaf.path().get(at) != cell)) break;
            index++;
        }
        return index;
    }

    private boolean separated(Leaf first, Leaf second) {
        int common = commonPrefix(List.of(first, second));
        int length = Math.min(first.path().size(), second.path().size());
        int separated = 0;
        for (int i = common; i < length; i++) {
            if (HunterPolyline.distance(first.path().get(i), second.path().get(i)) > splitWidth) {
                if (++separated >= 3) return true;
            } else separated = 0;
        }
        return false;
    }

    private List<Long> path(long cap, long cell, Map<Long, Long> parent) {
        List<Long> result = new ArrayList<>();
        for (long at = cell; at != cap; at = parent.get(at)) result.add(at);
        return new ArrayList<>(result.reversed());
    }

    private boolean forward(long cap, long cell) {
        double dx = HunterCell.x(cell) - HunterCell.x(cap);
        double dz = HunterCell.z(cell) - HunterCell.z(cap);
        double distance = Math.hypot(dx, dz);
        return distance <= MAX_REACH_CHUNKS && dx * Math.cos(tangent) + dz * Math.sin(tangent) >= distance * Math.cos(FORWARD_ANGLE);
    }

    private List<Long> simplified(long cap, List<Long> path) {
        if (path.isEmpty()) return List.of();
        List<Long> original = new ArrayList<>();
        original.add(cap);
        original.addAll(path);
        List<Long> simple = HunterPolyline.simplify(original);
        List<Long> result = new ArrayList<>();
        for (int i = 1; i < simple.size(); i++) {
            List<Long> leg = HunterTopology.interpolate(simple.get(i - 1), simple.get(i));
            long previous = leg.getFirst();
            for (long cell : leg.subList(1, leg.size())) {
                if (!view.knowledge(cell).trail() || excluded.contains(cell) || !view.exclusions().allowedStep(previous, cell)) return List.copyOf(path);
                result.add(cell);
                previous = cell;
            }
        }
        return List.copyOf(result);
    }
}
