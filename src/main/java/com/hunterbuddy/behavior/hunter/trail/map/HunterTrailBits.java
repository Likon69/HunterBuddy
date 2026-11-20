package com.hunterbuddy.behavior.hunter.trail.map;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

final class HunterTrailBits {
    private final Map<String, Map<Long, HunterLineBit>> byBranch = new HashMap<>();

    boolean put(HunterLineBit bit) {
        return !bit.equals(byBranch.computeIfAbsent(bit.branch(), id -> new LinkedHashMap<>()).put(bit.path().getFirst(), bit));
    }

    List<HunterLineBit> purge(Set<String> branches, Predicate<HunterLineBit> covered) {
        List<HunterLineBit> removed = new ArrayList<>();
        for (String id : branches) {
            Map<Long, HunterLineBit> own = byBranch.get(id);
            if (own == null) continue;
            own.values().removeIf(bit -> { boolean gone = covered.test(bit); if (gone) removed.add(bit); return gone; });
            if (own.isEmpty()) byBranch.remove(id);
        }
        return removed;
    }

    List<HunterLineBit> of(String branch) {
        return List.copyOf(byBranch.getOrDefault(branch, Map.of()).values());
    }

    List<HunterLineBit> of(Set<String> branches) {
        List<HunterLineBit> result = new ArrayList<>();
        branches.forEach(id -> result.addAll(of(id)));
        return result;
    }

    void forget(String branch) { byBranch.remove(branch); }
}
