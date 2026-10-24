package com.hunterbuddy.behavior.hunter;

import java.util.List;
import java.util.Map;

public record HunterCandidate(HunterNode node, Evidence evidence, double detourChunks, boolean softPublic) {
    public record Evidence(List<String> classes, Map<String, Double> rarity) {
        public Evidence {
            classes = List.copyOf(classes);
            rarity = Map.copyOf(rarity);
        }

        public double rarityOf(String crossingClass) { return rarity.getOrDefault(crossingClass, 0.0); }
    }

    public List<String> classes() { return evidence.classes(); }
}
