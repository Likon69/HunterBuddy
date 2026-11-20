package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import java.util.List;
import java.util.Map;

public record HunterMotif(int centerX, int centerZ, Map<HunterSignal.Kind, Long> counts, List<HunterSignal> window) {
    private static final int BLOCKS_PER_CHUNK = 16;

    public HunterMotif {
        counts = Map.copyOf(counts);
        window = List.copyOf(window);
    }

    public static HunterMotif of(List<HunterSignal> window, Map<HunterSignal.Kind, Long> counts) {
        double total = window.stream().mapToDouble(HunterSignal::count).sum();
        double x = window.stream().mapToDouble(signal -> signal.x() * (double) signal.count()).sum() / total;
        double z = window.stream().mapToDouble(signal -> signal.z() * (double) signal.count()).sum() / total;
        return new HunterMotif(Math.floorDiv((int) Math.round(x), BLOCKS_PER_CHUNK), Math.floorDiv((int) Math.round(z), BLOCKS_PER_CHUNK), counts, window);
    }

    public String describe() {
        return counts.entrySet().stream().sorted(Map.Entry.comparingByKey()).map(entry -> entry.getKey() + " x" + entry.getValue()).toList()
            + " center=" + centerX + "," + centerZ;
    }
}
