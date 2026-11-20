package com.hunterbuddy.behavior.hunter.perception.signals;

import java.util.Map;

public record HunterSignalPolicy(Map<HunterSignal.Kind, Integer> weights, long liveMs, int regionLimit,
                                 long ownMs, double ownRadius) {
    public HunterSignalPolicy { weights = Map.copyOf(weights); }
    public int weight(HunterSignal.Kind kind) { return weights.getOrDefault(kind, kind.defaultWeight); }
}
