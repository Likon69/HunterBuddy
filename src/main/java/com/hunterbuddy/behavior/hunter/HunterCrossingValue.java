package com.hunterbuddy.behavior.hunter;

import java.util.Map;
import java.util.TreeMap;

public final class HunterCrossingValue {
    public static final String CROSS = "CROSS";
    public static final String OBSERVE = "OBSERVE";
    public static final String CROSS_ALWAYS = "CROSS_ALWAYS";
    private static final double BLOCKS_PER_CHUNK = 16;
    private final HunterSettings settings;

    public HunterCrossingValue(HunterSettings settings) { this.settings = settings; }

    public HunterVerdict evaluate(HunterCandidate candidate, HunterSignalLearning learning, HunterCrossingCost cost, HunterCrossingGain gain) {
        Map<String, Double> byClass = byClass(candidate, learning);
        double probability = adjusted(candidate, union(byClass));
        HunterEconomics economics = new HunterEconomics(cost.seconds(), gain.seconds(), detourSeconds(candidate));
        return new HunterVerdict(economics.expected(probability) > 0, probability, byClass, economics);
    }

    private Map<String, Double> byClass(HunterCandidate candidate, HunterSignalLearning learning) {
        Map<String, Double> byClass = new TreeMap<>();
        double deviations = settings.decimal("learning-optimism");
        for (String crossingClass : candidate.classes()) {
            byClass.put(crossingClass, learning.upper(crossingClass, deviations) * (1 - candidate.evidence().rarityOf(crossingClass)));
        }
        return byClass;
    }

    private double union(Map<String, Double> byClass) {
        double miss = 1;
        for (double value : byClass.values()) miss *= 1 - value;
        return 1 - miss;
    }

    private double adjusted(HunterCandidate candidate, double probability) {
        return candidate.softPublic() ? probability * settings.decimal("public-multiplier") : probability;
    }

    private double detourSeconds(HunterCandidate candidate) {
        return candidate.detourChunks() * BLOCKS_PER_CHUNK * settings.decimal("crossing-move-seconds-per-block");
    }
}
