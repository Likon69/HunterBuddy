package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public final class HunterFrontierRanking {
    record RatedFrontier(HunterFrontier branch, int attempts, double score, long order) {}

    private static final Comparator<RatedFrontier> ORDER = Comparator.comparingInt(RatedFrontier::attempts)
        .thenComparing(Comparator.comparingDouble(RatedFrontier::score).reversed()).thenComparingLong(RatedFrontier::order);

    private final List<RatedFrontier> rated = new ArrayList<>();
    private String source = "";

    void reset() {
        rated.clear();
        source = "";
    }

    void add(RatedFrontier frontier) { rated.add(frontier); }

    HunterFrontier best() { return rated.stream().min(ORDER).map(RatedFrontier::branch).orElse(null); }

    void source(String value) { source = value; }

    public String source() { return source; }

    public String top(int count) {
        return rated.stream().sorted(ORDER).limit(count).map(entry -> entry.branch().id() + ":" + String.format(Locale.ROOT, "%.3f", entry.score()))
            .collect(Collectors.joining(","));
    }
}
