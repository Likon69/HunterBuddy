package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

final class HunterReturnPass {
    private final Set<String> arrivedThisPass = new HashSet<>();
    private final Set<String> skipNoted = new HashSet<>();
    private final Set<String> skipped = new HashSet<>();
    private record Refusal(long cell, int radius) {
        boolean holds(long here) {
            return Math.abs(HunterCell.x(here) - HunterCell.x(cell)) <= radius && Math.abs(HunterCell.z(here) - HunterCell.z(cell)) <= radius;
        }
    }

    private final Map<String, Refusal> refusals = new HashMap<>();
    private int settleDepth;

    int depth() { return settleDepth; }

    <T> T run(Supplier<T> pass) {
        if (settleDepth++ == 0) {
            arrivedThisPass.clear();
            skipNoted.clear();
        }
        try { return pass.get(); }
        finally { settleDepth--; }
    }

    void arrive(String id) { arrivedThisPass.add(id); }

    boolean arrived(String id) { return arrivedThisPass.contains(id); }

    boolean noteSkipLogged(String id) { return skipNoted.add(id); }

    void restartSkips() { skipped.clear(); }

    void skip(String id) { skipped.add(id); }

    void refuse(String id, long cell, int radius) { refusals.put(id, new Refusal(cell, radius)); }

    boolean refused(String id, long cell) {
        Refusal refusal = refusals.get(id);
        return refusal != null && refusal.holds(cell);
    }

    void clearRefusals() { refusals.clear(); }

    void releaseRefusals(long cell) { refusals.values().removeIf(refusal -> !refusal.holds(cell)); }

    boolean skipped(String id) { return skipped.contains(id); }
}
