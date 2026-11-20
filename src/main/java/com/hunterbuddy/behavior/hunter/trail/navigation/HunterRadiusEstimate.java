package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class HunterRadiusEstimate {
    public List<Estimate> of(Map<Integer, Long> counts, List<Integer> sides, long minimum) {
        List<Estimate> found = new ArrayList<>();
        for (int base : sides.stream().sorted().toList()) {
            if (base % 2 == 0 || !sides.contains(base + 1)) continue;
            long even = counts.getOrDefault(base + 1, 0L);
            long samples = counts.getOrDefault(base, 0L) + even;
            if (samples < minimum) continue;
            double share = (double) even / samples;
            found.add(new Estimate(base, share, 8 * share, samples));
        }
        return found;
    }

    public record Estimate(int base, double share, double remainder, long samples) {
        public String describe(HunterDimension dimension) {
            return String.format(Locale.ROOT, "PORTAL_RADIUS_ESTIMATE dim=%s base=%d share=%.3f s\u2248%.2f samples=%d estimate=true",
                dimension, base, share, remainder, samples);
        }
    }
}
