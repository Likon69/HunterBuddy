package com.hunterbuddy.behavior.hunter.memory.session;

import com.hunterbuddy.behavior.hunter.crossing.choice.HunterBetaCount;
import java.util.List;
import java.util.Map;

public record HunterLearningState(Map<String, HunterBetaCount> betas, List<Long> durations, String pendingNode, List<String> pendingClasses) {
    public HunterLearningState {
        betas = betas == null ? Map.of() : Map.copyOf(betas);
        durations = durations == null ? List.of() : List.copyOf(durations);
        pendingNode = pendingNode == null ? "" : pendingNode;
        pendingClasses = pendingClasses == null ? List.of() : List.copyOf(pendingClasses);
    }

    public HunterLearningState() { this(Map.of(), List.of(), "", List.of()); }
}
