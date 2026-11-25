package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class HunterSelectionView {
    public record View(HunterSelectionPlan plan, String text, Map<String, String> skipped) {}
    private static final Map<String, View> CURRENT = new ConcurrentHashMap<>();

    private HunterSelectionView() {}

    public static View get(String server) { return CURRENT.get(String.valueOf(server)); }

    public static View shown(String server) { return HunterMapOrders.cancelQueued(server) ? null : get(server); }

    static void show(String server, HunterSelectionPlan plan, String text, Map<String, String> skipped) {
        CURRENT.put(String.valueOf(server), new View(plan, text, Map.copyOf(skipped)));
    }
}
