package com.hunterbuddy.behavior.hunter.perception.found;

import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

public record HunterFoundSite(Kind kind, HunterDimension dimension, double x, double z, Map<HunterSignal.Kind, Long> evidence) {
    public HunterFoundSite {
        Objects.requireNonNull(kind);
        Objects.requireNonNull(dimension);
        if (!Double.isFinite(x) || !Double.isFinite(z)) throw new IllegalArgumentException("Invalid found site center");
        evidence = Map.copyOf(evidence);
    }

    public enum Kind { STASH, BASE }

    public String center() { return Math.round(x) + "," + Math.round(z); }
    public String waypoint() {
        String id = String.format("%06x", Objects.hash(Math.round(x), Math.round(z)) & 0xffffff);
        return "FOUND_" + kind + " " + id;
    }
    public String evidenceText() {
        return evidence.entrySet().stream().sorted(Map.Entry.comparingByKey())
            .map(entry -> entry.getKey() + " x" + entry.getValue()).collect(Collectors.joining(" "));
    }
}
