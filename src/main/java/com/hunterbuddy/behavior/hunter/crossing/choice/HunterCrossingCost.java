package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class HunterCrossingCost {
    private static final double MILLIS_PER_SECOND = 1000.0;
    private final HunterSettings settings;
    private final List<Long> durations = new ArrayList<>();

    public HunterCrossingCost(HunterSettings settings) { this.settings = settings; }

    public double seconds() {
        if (durations.size() < settings.integer("cost-min-samples")) return settings.decimal("crossing-cost-seconds");
        return median(durations) / MILLIS_PER_SECOND;
    }

    public void measured(long durationMs) {
        durations.add(durationMs);
        while (durations.size() > settings.integer("cost-window")) durations.removeFirst();
    }

    public List<Long> snapshot() { return List.copyOf(durations); }

    public void restore(List<Long> saved) {
        durations.clear();
        durations.addAll(saved);
    }

    private static double median(List<Long> values) {
        List<Long> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 1 ? sorted.get(middle) : (sorted.get(middle - 1) + sorted.get(middle)) / 2.0;
    }
}
