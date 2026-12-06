package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Predicate;

public final class HunterMapOrders {
    public enum Kind {
        FORGET_POINT("forget-point"), FORGET_VISIBLE("forget-visible"), GO_POINT("go-point"), GO_CELL("go-cell"), FOLLOW_SELECTION("follow-selection"),
            CROSS_SELECTION("cross-selection"), CROSS_LOOK("cross-look"), ADD_VISIT("add-visit"), REMOVE_VISIT("remove-visit"), CANCEL("cancel"), LAND("land");

        public final String label;

        Kind(String label) { this.label = label; }
    }

    public record Order(Kind kind, List<String> exits, HunterDimension dimension, long cell) {
        public Order(Kind kind, List<String> exits) { this(kind, exits, null, 0); }

        public boolean selection() { return kind == Kind.FOLLOW_SELECTION || kind == Kind.CROSS_SELECTION; }
    }

    public record Note(HunterOrderState state, String reason) {}

    private record Applied(int points, long at) {}

    private enum GoState { ACTIVE, ENDED, REFUSED }

    private record Go(String text, GoState state, long at) {
        boolean active() { return state == GoState.ACTIVE; }

        boolean refused() { return state == GoState.REFUSED; }
    }

    private static final Map<String, Queue<Order>> PENDING = new ConcurrentHashMap<>();
    private static final Map<String, Applied> APPLIED = new ConcurrentHashMap<>();
    private static final Map<String, Go> GO = new ConcurrentHashMap<>();
    private static final Map<String, String> LAST = new ConcurrentHashMap<>();
    private static final Map<String, Note> NOTES = new ConcurrentHashMap<>();

    private HunterMapOrders() {}

    public static void requeue(String server, List<Order> orders) {
        if (orders.isEmpty()) return;
        PENDING.computeIfAbsent(String.valueOf(server), key -> new ConcurrentLinkedQueue<>()).addAll(orders);
    }

    public static List<Order> snapshot(String server) {
        Queue<Order> queue = PENDING.get(String.valueOf(server));
        return queue == null ? List.of() : queue.stream().filter(HunterMapOrders::persisted).toList();
    }

    public static void restore(String server, List<Order> saved) {
        Queue<Order> queue = PENDING.get(String.valueOf(server));
        if (queue != null && !queue.isEmpty()) return;
        List<Order> orders = saved.stream().filter(HunterMapOrders::persisted).toList();
        if (orders.isEmpty()) return;
        PENDING.computeIfAbsent(String.valueOf(server), key -> new ConcurrentLinkedQueue<>()).addAll(orders);
        running(server, label(orders.getFirst()) + ": queued: starts when the bot is turned on");
    }

    private static boolean persisted(Order order) { return order.selection() || order.kind() == Kind.CROSS_LOOK; }

    public static void place(String server, Order order) {
        boolean off = !HunterBotPause.available();
        if (off && order.kind() == Kind.LAND) {
            trace(order, "refused", "bot is off");
            refuse(server, "land: refused: bot is off");
            return;
        }
        if (off && goes(order) && !queuedWhenOff(order)) {
            trace(order, "refused", "bot is off");
            refuse(server, label(order) + ": refused: bot is off");
            return;
        }
        Queue<Order> queue = PENDING.computeIfAbsent(String.valueOf(server), key -> new ConcurrentLinkedQueue<>());
        if (goes(order)) queue.removeIf(old -> {
            if (!goes(old)) return false;
            trace(old, "replaced", "superseded by " + order.kind());
            return true;
        });
        trace(order, "queued", off ? "bot is off, starts when it is turned on" : "waiting for the pilot");
        if (order.kind() == Kind.CANCEL && queue.removeIf(HunterMapOrders::goes)) GO.remove(String.valueOf(server));
        if (order.kind() == Kind.CANCEL && landPending(server)) ended(server, "land: cancelled");
        queue.add(order);
        if (goes(order)) HunterBotPause.resume();
        if (order.kind() == Kind.LAND) ended(server, "land: queued");
        if (goes(order)) running(server, label(order) + (off ? ": queued: starts when the bot is turned on" : ": queued"));
    }

    private static void trace(Order order, String state, String reason) {
        HunterBuddyAddon.LOG.info("HunterBot MAP_ORDER kind=" + order.kind() + " state=" + state + " reason=" + reason);
    }

    private static boolean isGo(Order order) { return order.kind() == Kind.GO_POINT || order.kind() == Kind.GO_CELL; }

    private static boolean queuedWhenOff(Order order) { return isGo(order) || order.selection() || order.kind() == Kind.CROSS_LOOK; }

    private static String label(Order order) {

        if (order.kind() == Kind.FOLLOW_SELECTION) {
            return "follow selection";
        }
        if (order.kind() == Kind.CROSS_SELECTION) {
            return "cross and follow selection";
        }
        if (order.kind() == Kind.CROSS_LOOK) {
            return "cross here and look";
        }
        return "go to point";
    }

    private static boolean goes(Order order) { return order.kind() == Kind.GO_POINT || order.kind() == Kind.GO_CELL || order.selection()
        || order.kind() == Kind.CROSS_LOOK; }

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
    public static boolean crossingOrderPending(String server) { return crossingOrderPending(server, order -> true); }

    public static boolean portalCrossingPending(String server, HunterDimension here) {
        return crossingOrderPending(server, order -> order.kind() == Kind.CROSS_LOOK || order.dimension() == null || order.dimension() == here);
    }

    private static boolean crossingOrderPending(String server, Predicate<Order> crossing) {
        Queue<Order> queue = PENDING.get(String.valueOf(server));
        return queue != null && queue.stream().noneMatch(order -> order.kind() == Kind.CANCEL)
            && queue.stream().anyMatch(order -> (order.kind() == Kind.CROSS_SELECTION || order.kind() == Kind.CROSS_LOOK) && crossing.test(order));
    }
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

    public static void running(String server, String text) { note(server, text, GoState.ACTIVE); }

    public static void ended(String server, String text) { note(server, text, GoState.ENDED); }

    private static void note(String server, String text, GoState state) {
        GO.put(String.valueOf(server), new Go(text, state, System.currentTimeMillis()));
        LAST.put(String.valueOf(server), text);
    }

    public static void refuse(String server, String text) { note(server, text, GoState.REFUSED); }

    public static boolean refused(String server, long millis) {
        Go go = GO.get(String.valueOf(server));
        return go != null && go.refused() && System.currentTimeMillis() - go.at() < millis;
    }

    public static void serverChanged(String previous, String next) {
        if (!String.valueOf(previous).equals(String.valueOf(next))) clear(previous);
    }

    public enum Closing { STOP_FROM_MAP }

    private static final Map<String, Closing> NEXT_CLOSING = new ConcurrentHashMap<>();

    public static void stopFromMap(String server) { NEXT_CLOSING.put(String.valueOf(server), Closing.STOP_FROM_MAP); }

    public static void closed(String server) {
        APPLIED.remove(String.valueOf(server));
        Closing closing = NEXT_CLOSING.remove(String.valueOf(server));
        if (landPending(server)) {
            takeLand(server);
            ended(server, closing == Closing.STOP_FROM_MAP ? "land: done by the stop" : "land: cancelled");
        }
        Queue<Order> queue = PENDING.get(String.valueOf(server));
        Order go = queue == null ? null : queue.stream().filter(HunterMapOrders::goes).findFirst().orElse(null);
        if (go != null) running(server, label(go) + ": queued: starts when the bot is turned on");
        else release(server);
    }

    private static void clear(String server) {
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

    public static void noted(String server, HunterOrderState state, String reason) { NOTES.put(String.valueOf(server), new Note(state, reason)); }

    public static Note lastNote(String server) { return NOTES.get(String.valueOf(server)); }
}
