package com.hunterbuddy.behavior.hunter.trail.map;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathReason;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTopology;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.LongPredicate;

final class HunterMapGraph {
    private static final int MAX_GRAPH_EXPANSIONS = 16384;
    private final Map<Long, Map<Long, Double>> edges = new HashMap<>();
    private long revision = -1;

    void clear() { edges.clear(); revision = -1; }

    void refresh(HunterTrailMap map) {
        if (revision == map.revision()) return;
        edges.clear();
        for (HunterTrailMap.Branch branch : map.branches()) connect(branch.line());
        for (HunterTrailMap.Junction junction : map.junctions()) {
            List<HunterTrailMap.Port> ports = junction.ports().stream().filter(port -> map.branch(port.branch()) != null
                && map.branch(port.branch()).line().contains(port.cell())).toList();
            for (int i = 0; i < ports.size(); i++) for (int j = i + 1; j < ports.size(); j++) {
                connect(HunterTopology.interpolate(ports.get(i).cell(), ports.get(j).cell()));
            }
        }
        revision = map.revision();
    }

    private void connect(List<Long> line) {
        for (long cell : line) edges.computeIfAbsent(cell, key -> new HashMap<>());
        for (int i = 1; i < line.size(); i++) {
            long a = line.get(i - 1);
            long b = line.get(i);
            double length = HunterPolyline.distance(a, b);
            edges.get(a).put(b, length);
            edges.get(b).put(a, length);
        }
    }

    boolean contains(long cell) { return edges.containsKey(cell); }

    HunterPathResult<List<Long>> path(long from, long to, LongPredicate forbidden) {
        if (!contains(from) || !contains(to)) return new HunterPathResult.None<>(HunterPathReason.UNREACHABLE);
        Map<Long, Double> cost = new HashMap<>();
        Map<Long, Long> previous = new HashMap<>();
        PriorityQueue<Visit> open = new PriorityQueue<>(Comparator.comparingDouble(Visit::estimate));
        cost.put(from, 0.0);
        open.add(new Visit(from, 0, HunterPolyline.distance(from, to)));
        int expanded = 0;
        while (!open.isEmpty()) {
            if (++expanded > MAX_GRAPH_EXPANSIONS) return new HunterPathResult.None<>(HunterPathReason.BUDGET);
            Visit current = open.remove();
            if (current.cost() > cost.getOrDefault(current.cell(), Double.POSITIVE_INFINITY)) continue;
            if (current.cell() == to) {
                List<Long> line = new ArrayList<>();
                long cell = to;
                line.add(cell);
                while (cell != from) { cell = previous.get(cell); line.add(cell); }
                return new HunterPathResult.Ready<>(List.copyOf(line.reversed()));
            }
            for (var edge : edges.get(current.cell()).entrySet()) {
                long next = edge.getKey();
                if (forbidden.test(next)) continue;
                double candidate = current.cost() + edge.getValue();
                if (candidate >= cost.getOrDefault(next, Double.POSITIVE_INFINITY)) continue;
                cost.put(next, candidate);
                previous.put(next, current.cell());
                open.add(new Visit(next, candidate, candidate + HunterPolyline.distance(next, to)));
            }
        }
        return new HunterPathResult.None<>(HunterPathReason.UNREACHABLE);
    }

    private record Visit(long cell, double cost, double estimate) {}
}
