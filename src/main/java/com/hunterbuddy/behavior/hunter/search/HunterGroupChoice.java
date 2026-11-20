package com.hunterbuddy.behavior.hunter.search;

import java.util.Comparator;
import java.util.List;

final class HunterGroupChoice {
    private HunterGroupChoice() {}

    static HunterSearchTarget nearest(List<HunterSearchTarget> targets, double x, double z) {
        return targets.stream().min(Comparator.comparingLong((HunterSearchTarget target) -> Math.round(target.distance(x, z) / 16))
            .thenComparing(target -> -target.members().size()).thenComparing(target -> target.distance(x, z)).thenComparing(HunterSearchTarget::id)).orElse(null);
    }
}
