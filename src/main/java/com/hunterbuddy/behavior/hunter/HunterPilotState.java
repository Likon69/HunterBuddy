package com.hunterbuddy.behavior.hunter;

import java.util.List;
import java.util.Map;
import java.util.Set;

public record HunterPilotState(int version, Map<String, Integer> attempts, Set<String> deferred,
                               Map<HunterDimension, HunterBranchState> branches, List<HunterFoundSite> reportedSites,
                               List<HunterSkip> skips, List<HunterCrossing> crossings, boolean regearReset, String endCandidate) {
    public HunterPilotState {
        if (version != 1) throw new IllegalArgumentException("Unsupported hunter pilot state version " + version + "; expected 1");
        attempts = Map.copyOf(attempts);
        deferred = Set.copyOf(deferred);
        branches = Map.copyOf(branches);
        reportedSites = reportedSites == null ? List.of() : List.copyOf(reportedSites);
        skips = skips == null ? List.of() : List.copyOf(skips);
        crossings = crossings == null ? List.of() : List.copyOf(crossings);
        endCandidate = endCandidate == null ? "" : endCandidate;
        if (attempts.values().stream().anyMatch(value -> value < 0)) throw new IllegalArgumentException("Invalid hunter frontier attempts");
    }

    public HunterPilotState() { this(1, Map.of(), Set.of(), Map.of(), List.of(), List.of(), List.of(), false, ""); }
}
