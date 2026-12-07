package com.hunterbuddy.modules.highwaynav.route;

import com.hunterbuddy.modules.highwaynav.network.Edge;
import com.hunterbuddy.modules.highwaynav.network.Highway;
import com.hunterbuddy.modules.highwaynav.network.HighwayNetwork;
import com.hunterbuddy.modules.highwaynav.network.Vec2d;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

final class HighwaySearch {
    static final double END_REACH = 10.0;

    private record Entry(double cost, int node) {}

    private final Vec2d player;
    private final Highway playerHighway;
    private final Vec2d goal;
    private final Highway goalHighway;
    private final double[] cost = new double[HighwayNetwork.NODES.size()];
    private final int[] previous = new int[HighwayNetwork.NODES.size()];
    private final Edge[] previousEdge = new Edge[HighwayNetwork.NODES.size()];
    private double total = Double.MAX_VALUE;

    private HighwaySearch(Vec2d player, Highway playerHighway, Vec2d goal, Highway goalHighway) {
        this.player = player;
        this.playerHighway = playerHighway;
        this.goal = goal;
        this.goalHighway = goalHighway;
        Arrays.fill(cost, Double.MAX_VALUE);
        Arrays.fill(previous, -1);
    }

    static HighwaySearch run(Vec2d player, Highway playerHighway, Vec2d entry, Vec2d goal, Highway goalHighway) {
        HighwaySearch search = new HighwaySearch(player, playerHighway, goal, goalHighway);
        search.spread(entry);
        return search;
    }

    double total() { return total; }

    Route route() {
        int last = bestExit();
        if (last < 0) return null;
        List<Leg> legs = new ArrayList<>();
        int first = last;
        for (; previous[first] != -1; first = previous[first]) {
            Edge edge = previousEdge[first];
            legs.add(new Leg(HighwayNetwork.NODES.get(previous[first]).pos(), HighwayNetwork.NODES.get(first).pos(), edge.highway(), edge.distance()));
        }
        Collections.reverse(legs);
        Vec2d start = HighwayNetwork.NODES.get(first).pos();
        if (HighwayNetwork.dist(player, start) > END_REACH) legs.add(0, leg(player, start, playerHighway));
        Vec2d end = HighwayNetwork.NODES.get(last).pos();
        if (HighwayNetwork.dist(end, goal) > END_REACH) legs.add(leg(end, goal, goalHighway));
        return Route.of(legs);
    }

    private void spread(Vec2d entry) {
        PriorityQueue<Entry> queue = new PriorityQueue<>(Comparator.comparingDouble(Entry::cost));
        double approach = HighwayNetwork.dist(player, entry);
        for (int node : HighwayNetwork.nodesOnHighway(playerHighway)) {
            cost[node] = approach + HighwayNetwork.dist(entry, HighwayNetwork.NODES.get(node).pos());
            queue.offer(new Entry(cost[node], node));
        }
        while (!queue.isEmpty()) {
            Entry top = queue.poll();
            if (top.cost() > cost[top.node()]) continue;
            for (Edge edge : HighwayNetwork.edgesFrom(top.node())) {
                double next = top.cost() + edge.distance();
                if (next >= cost[edge.to()]) continue;
                cost[edge.to()] = next;
                previous[edge.to()] = top.node();
                previousEdge[edge.to()] = edge;
                queue.offer(new Entry(next, edge.to()));
            }
        }
    }

    private int bestExit() {
        int best = -1;
        total = Double.MAX_VALUE;
        for (int node : HighwayNetwork.nodesOnHighway(goalHighway)) {
            if (cost[node] == Double.MAX_VALUE) continue;
            double through = cost[node] + HighwayNetwork.dist(HighwayNetwork.NODES.get(node).pos(), goal);
            if (through < total) {
                total = through;
                best = node;
            }
        }
        return best;
    }

    private static Leg leg(Vec2d from, Vec2d to, Highway highway) {
        return new Leg(from, to, highway, HighwayNetwork.dist(from, to));
    }
}
