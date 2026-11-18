package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

final class HunterMapOrders {
    enum Kind {
        FORGET_POINT("forget-point"), FORGET_VISIBLE("forget-visible");

        final String label;

        Kind(String label) { this.label = label; }
    }

    record Order(Kind kind, List<String> exits) {}

    private record Applied(int points, long at) {}

    private static final Map<String, Queue<Order>> PENDING = new ConcurrentHashMap<>();
    private static final Map<String, Applied> APPLIED = new ConcurrentHashMap<>();

    private HunterMapOrders() {}

    static void place(String server, Order order) {
        PENDING.computeIfAbsent(String.valueOf(server), key -> new ConcurrentLinkedQueue<>()).add(order);
    }

    static List<Order> drain(String server) {
        Queue<Order> queue = PENDING.get(String.valueOf(server));
        List<Order> orders = new ArrayList<>();
        for (Order order = queue == null ? null : queue.poll(); order != null; order = queue.poll()) orders.add(order);
        return orders;
    }

    static void applied(String server, int points) {
        APPLIED.put(String.valueOf(server), new Applied(points, System.currentTimeMillis()));
    }

    static String describe(String server, long millis) {
        Applied applied = APPLIED.get(String.valueOf(server));
        if (applied != null && System.currentTimeMillis() - applied.at() < millis) return "forgot " + applied.points() + " point(s)";
        return HunterBranchRequest.current(server) == null ? null : HunterBranchRequest.describe(server);
    }
}
