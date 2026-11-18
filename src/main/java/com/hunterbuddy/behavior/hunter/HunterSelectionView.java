package com.hunterbuddy.behavior.hunter;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class HunterSelectionView {
    record View(HunterSelectionPlan plan, String text, Map<String, String> skipped) {}
    private static final Map<String, View> CURRENT = new ConcurrentHashMap<>();

    private HunterSelectionView() {}

    static View get(String server) { return CURRENT.get(String.valueOf(server)); }

    static void show(String server, HunterSelectionPlan plan, String text, Map<String, String> skipped) {
        CURRENT.put(String.valueOf(server), new View(plan, text, Map.copyOf(skipped)));
    }
}
