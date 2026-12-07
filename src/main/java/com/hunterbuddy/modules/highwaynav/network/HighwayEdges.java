package com.hunterbuddy.modules.highwaynav.network;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

final class HighwayEdges {
    private HighwayEdges() {}

    static List<Edge> build(List<Highway> highways, List<Intersection> nodes) {
        List<Edge> edges = new ArrayList<>();
        for (Highway highway : highways) {
            List<Integer> onHighway = new ArrayList<>();
            for (int i = 0; i < nodes.size(); i++) {
                if (nodes.get(i).highways().contains(highway)) onHighway.add(i);
            }
            onHighway.sort(Comparator.comparingDouble(index -> running(highway, nodes.get(index).pos())));
            for (int k = 0; k < onHighway.size() - 1; k++) {
                int from = onHighway.get(k);
                int to = onHighway.get(k + 1);
                double distance = HighwayNetwork.dist(nodes.get(from).pos(), nodes.get(to).pos());
                edges.add(new Edge(from, to, distance, highway));
                edges.add(new Edge(to, from, distance, highway));
            }
        }
        return Collections.unmodifiableList(edges);
    }

    private static double running(Highway highway, Vec2d point) {
        return highway.isDiagonal() || highway.isHorizontal() ? point.x() : point.z();
    }
}
