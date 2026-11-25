package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class HunterMapOrders {
    public enum Kind {
        FORGET_POINT("forget-point"), FORGET_VISIBLE("forget-visible"), GO_POINT("go-point"), GO_CELL("go-cell"), FOLLOW_SELECTION("follow-selection"),
            CROSS_SELECTION("cross-selection"), CROSS_PORTAL("cross-portal"), CROSS_CELL("cross-cell"), CANCEL("cancel"), LAND("land");

        public final String label;

        Kind(String label) { this.label = label; }
    }

    public record Order(Kind kind, List<String> exits, HunterDimension dimension, long cell, Double entryHeading) {
        public Order(Kind kind, List<String> exits) { this(kind, exits, null, 0, null); }

        public Order(Kind kind, List<String> exits, HunterDimension dimension, long cell) { this(kind, exits, dimension, cell, null); }

        public boolean entry() { return entryHeading != null; }

        public boolean selection() { return kind == Kind.FOLLOW_SELECTION || kind == Kind.CROSS_SELECTION; }
    }

    private record Applied(int points, long at) {}

    private record Go(String text, boolean active, long at) {}

    private static final Map<String, Queue<Order>> PENDING = new ConcurrentHashMap<>();
    private static final Map<String, Applied> APPLIED = new ConcurrentHashMap<>();
    private static final Map<String, Go> GO = new ConcurrentHashMap<>();
    private static final Map<String, String> LAST = new ConcurrentHashMap<>();

    private HunterMapOrders() {}

    public static void requeue(String server, List<Order> orders) {
        if (orders.isEmpty()) return;
        PENDING.computeIfAbsent(String.valueOf(server), key -> new ConcurrentLinkedQueue<>()).addAll(orders);
    }

    public static void place(String server, Order order) {
        boolean off = !HunterBotPause.available();
        if (off && order.kind() == Kind.LAND) {
            go(server, "land: refused: bot is off", false);
            return;
        }
        if (off && goes(order) && !queuedWhenOff(order)) {
            go(server, label(order) + ": refused: bot is off", false);
            return;
        }
        Queue<Order> queue = PENDING.computeIfAbsent(String.valueOf(server), key -> new ConcurrentLinkedQueue<>());
        if (order.selection()) queue.removeIf(Order::selection);
        if (order.kind() == Kind.CANCEL && queue.removeIf(HunterMapOrders::goes)) GO.remove(String.valueOf(server));
        if (order.kind() == Kind.CANCEL && landPending(server)) go(server, "land: cancelled", false);
        if (off && isGo(order)) queue.removeIf(HunterMapOrders::isGo);
        queue.add(order);
        if (order.kind() == Kind.LAND) go(server, "land: queued", false);
        if (goes(order)) go(server, label(order) + (off ? ": queued: starts when the bot is turned on" : ": queued"), true);
    }

    private static boolean isGo(Order order) { return order.kind() == Kind.GO_POINT || order.kind() == Kind.GO_CELL; }

    private static boolean queuedWhenOff(Order order) { return isGo(order) || order.kind() == Kind.FOLLOW_SELECTION; }

    private static String label(Order order) {

        if (order.kind() == Kind.FOLLOW_SELECTION) {
            return "follow selection";
        }
        if (order.kind() == Kind.CROSS_SELECTION) {
            return "cross and follow selection";
        }
        if (order.kind() == Kind.CROSS_PORTAL) {
            return "cross portal";
        }
        if (order.kind() == Kind.CROSS_CELL) {
            return "cross here";
        }
        return "go to point";
    }

    private static boolean goes(Order order) { return order.kind() == Kind.GO_POINT || order.kind() == Kind.GO_CELL || order.selection()
        || order.kind() == Kind.CROSS_PORTAL || order.kind() == Kind.CROSS_CELL; }

    public static boolean cancelQueued(String server) {
        Queue<Order> queue = PENDING.get(String.valueOf(server));
        return queue != null && queue.stream().anyMatch(order -> order.kind() == Kind.CANCEL);
    }

    public static boolean goPending(String server) {
        Queue<Order> queue = PENDING.get(String.valueOf(server));
        return queue != null && queue.stream().anyMatch(HunterMapOrders::goes);
    }

    private static Order next(String server) {
        Queue<Order> queue = PENDING.get(String.valueOf(server));
        return queue == null ? null : queue.peek();
    }

    public static boolean selectionPending(String server) { Order order = peekSelection(server); return order != null && order.kind() == Kind.FOLLOW_SELECTION; }
    public static boolean crossSelectionPending(String server) { Order order = peekSelection(server); return order != null && order.kind() == Kind.CROSS_SELECTION; }
    public static Order peekSelection(String server) {
        Queue<Order> queue = PENDING.get(String.valueOf(server));
        return queue == null ? null : queue.stream().filter(Order::selection).findFirst().orElse(null);
    }
    public static boolean otherPending(String server) {
        Queue<Order> queue = PENDING.get(String.valueOf(server));
        return queue != null && queue.stream().anyMatch(order -> order.kind() == Kind.CANCEL || goes(order) && order.kind() != Kind.FOLLOW_SELECTION);
    }
    public static boolean landPending(String server) {
        Queue<Order> queue = PENDING.get(String.valueOf(server));
        return queue != null && queue.stream().anyMatch(order -> order.kind() == Kind.LAND);
    }
    public static void takeLand(String server) {
        Queue<Order> queue = PENDING.get(String.valueOf(server));
        if (queue != null) queue.removeIf(order -> order.kind() == Kind.LAND);
    }
    public static boolean cancelPending(String server) { Order order = next(server); return order != null && order.kind() == Kind.CANCEL; }

    public static Order takeSelection(String server) {
        Order order = peekSelection(server);
        return order != null && PENDING.get(String.valueOf(server)).remove(order) ? order : null;
    }

    public static List<Order> drain(String server) {
        Queue<Order> queue = PENDING.get(String.valueOf(server));
        List<Order> orders = new ArrayList<>();
        for (Order order = queue == null ? null : queue.poll(); order != null; order = queue.poll()) orders.add(order);
        return orders;
    }

    public static void applied(String server, int points) {
        APPLIED.put(String.valueOf(server), new Applied(points, System.currentTimeMillis()));
    }

    public static void go(String server, String text, boolean active) {
        GO.put(String.valueOf(server), new Go(text, active, System.currentTimeMillis()));
        LAST.put(String.valueOf(server), text);
    }

    public static void clear(String server) {
        PENDING.remove(String.valueOf(server));
        APPLIED.remove(String.valueOf(server));
        GO.remove(String.valueOf(server));
    }

    public static void release(String server) {
        GO.computeIfPresent(String.valueOf(server), (key, go) -> go.active() ? null : go);
    }

    public static boolean active(String server) {
        Go go = GO.get(String.valueOf(server));
        return go != null && go.active();
    }

    public static String describe(String server, long millis) {
        Go go = GO.get(String.valueOf(server));
        if (go != null && (go.active() || System.currentTimeMillis() - go.at() < millis)) return go.text();
        Applied applied = APPLIED.get(String.valueOf(server));
        if (applied != null && System.currentTimeMillis() - applied.at() < millis) return "forgot " + applied.points() + " point(s)";
        return HunterBranchRequest.current(server) == null ? LAST.get(String.valueOf(server)) : HunterBranchRequest.describe(server);
    }

    public static String last(String server) { return LAST.get(String.valueOf(server)); }
}
