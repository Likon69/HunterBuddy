package com.hunterbuddy.modules.highwaynav.network;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class HighwayNetwork {
    public static final List<Highway> HIGHWAYS = HighwayLayout.build();
    public static final List<Intersection> NODES = HighwayIntersections.build(HIGHWAYS);
    private static final List<Edge> EDGES = HighwayEdges.build(HIGHWAYS, NODES);
    private static final Map<Integer, List<Edge>> ADJACENCY = adjacency();

    private HighwayNetwork() {}

    public static double dist(Vec2d a, Vec2d b) {
        return Math.hypot(a.x() - b.x(), a.z() - b.z());
    }

    public static List<Integer> nodesOnHighway(Highway highway) {
        List<Integer> result = new ArrayList<>();
        for (int i = 0; i < NODES.size(); i++) {
            if (NODES.get(i).highways().contains(highway)) result.add(i);
        }
        return result;
    }

    public static List<Edge> edgesFrom(int node) {
        return ADJACENCY.getOrDefault(node, List.of());
    }

    private static Map<Integer, List<Edge>> adjacency() {
        Map<Integer, List<Edge>> adjacency = new HashMap<>();
        for (int i = 0; i < NODES.size(); i++) adjacency.put(i, new ArrayList<>());
        for (Edge edge : EDGES) adjacency.get(edge.from()).add(edge);
        return adjacency;
    }
}
