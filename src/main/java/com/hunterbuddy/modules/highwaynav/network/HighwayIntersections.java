package com.hunterbuddy.modules.highwaynav.network;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class HighwayIntersections {
    private static final double TOLERANCE = 1.0;
    private static final double MERGE_DISTANCE = 1.5;
    private static final double PARALLEL = 1e-9;

    private HighwayIntersections() {}

    public static Vec2d intersect(Highway a, Highway b) {
        double[] first = linear(a);
        double[] second = linear(b);
        double determinant = first[0] * second[1] - second[0] * first[1];
        if (Math.abs(determinant) < PARALLEL) return null;
        return new Vec2d((first[2] * second[1] - second[2] * first[1]) / determinant,
            (first[0] * second[2] - second[0] * first[2]) / determinant);
    }

    static List<Intersection> build(List<Highway> highways) {
        List<Vec2d> positions = new ArrayList<>();
        List<List<Highway>> crossing = new ArrayList<>();
        for (int i = 0; i < highways.size(); i++) {
            for (int j = i + 1; j < highways.size(); j++) {
                Highway a = highways.get(i);
                Highway b = highways.get(j);
                Vec2d point = intersect(a, b);
                if (point == null || !a.contains(point.x(), point.z(), TOLERANCE) || !b.contains(point.x(), point.z(), TOLERANCE)) continue;
                int node = nodeNear(positions, point);
                if (node < 0) {
                    positions.add(new Vec2d(Math.round(point.x()), Math.round(point.z())));
                    crossing.add(new ArrayList<>());
                    node = positions.size() - 1;
                }
                crossing.get(node).add(a);
                crossing.get(node).add(b);
            }
        }
        List<Intersection> nodes = new ArrayList<>();
        for (int i = 0; i < positions.size(); i++) nodes.add(new Intersection(positions.get(i), crossing.get(i).stream().distinct().toList()));
        return Collections.unmodifiableList(nodes);
    }

    private static int nodeNear(List<Vec2d> positions, Vec2d point) {
        for (int i = 0; i < positions.size(); i++) {
            if (HighwayNetwork.dist(positions.get(i), point) <= MERGE_DISTANCE) return i;
        }
        return -1;
    }

    private static double[] linear(Highway highway) {
        return switch (highway.type()) {
            case CARDINAL, RING_ROAD, GRID -> highway.isHorizontal()
                ? new double[]{0, 1, highway.constCoord()}
                : new double[]{1, 0, highway.constCoord()};
            case DIAGONAL, DIAMOND -> highway.isHorizontal()
                ? new double[]{1, 1, highway.constCoord()}
                : new double[]{1, -1, highway.constCoord()};
        };
    }
}
