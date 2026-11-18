package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class HunterTrailBits {
    private final Map<String, Map<String, HunterLineBit>> byBranch = new HashMap<>();

    boolean put(HunterLineBit bit) {
        String key = bit.path().getFirst() + ":" + bit.path().getLast();
        return !bit.equals(byBranch.computeIfAbsent(bit.branch(), id -> new LinkedHashMap<>()).put(key, bit));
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
