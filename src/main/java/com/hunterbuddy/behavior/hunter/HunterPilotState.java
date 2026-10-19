package com.hunterbuddy.behavior.hunter;

import java.util.Map;
import java.util.Set;

public record HunterPilotState(int version, Map<String, Integer> attempts, Set<String> deferred,
                               Map<HunterDimension, HunterBranchState> branches) {
    public HunterPilotState {
        if (version != 1) throw new IllegalArgumentException("Unsupported hunter pilot state version " + version + "; expected 1");
        attempts = Map.copyOf(attempts);
        deferred = Set.copyOf(deferred);
        branches = Map.copyOf(branches);
        if (attempts.values().stream().anyMatch(value -> value < 0)) throw new IllegalArgumentException("Invalid hunter frontier attempts");
    }

    public HunterPilotState() { this(1, Map.of(), Set.of(), Map.of()); }
}
