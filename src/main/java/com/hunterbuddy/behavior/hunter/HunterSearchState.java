package com.hunterbuddy.behavior.hunter;

import java.util.Map;
import java.util.stream.Collectors;

public record HunterSearchState(HunterSearchRequest request, HunterSearchTarget target, HunterSurveyRun survey, Map<String, Long> islands) {
    static final HunterSearchState NONE = new HunterSearchState(null, null, null, Map.of());

    public HunterSearchState {
        islands = islands == null ? Map.of() : islands.entrySet().stream().filter(entry -> entry.getKey() != null && entry.getValue() != null)
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    boolean valid() {
        return (request == null || request.valid()) && (target == null || target.valid()) && (survey == null || survey.valid());
    }
}
