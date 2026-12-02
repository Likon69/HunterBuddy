package com.hunterbuddy.behavior.hunter.route.line;

import java.util.List;

public record HunterPortalExamsState(List<Exam> exams, List<Visit> visits) {
    public static final HunterPortalExamsState EMPTY = new HunterPortalExamsState(List.of(), List.of());

    public record Exam(String portal, String verdict, int analysed, int cells, long visit, boolean reached, int tries) {}

    public record Visit(long cell, String portal) {}

    public HunterPortalExamsState {
        exams = exams == null ? List.of() : List.copyOf(exams);
        visits = visits == null ? List.of() : List.copyOf(visits);
    }
}
