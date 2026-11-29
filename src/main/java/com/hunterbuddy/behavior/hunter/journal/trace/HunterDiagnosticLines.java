package com.hunterbuddy.behavior.hunter.journal.trace;

import java.util.Set;

public final class HunterDiagnosticLines {
    private static final String PREFIX = "HunterBot ";
    private static final Set<String> TOKENS = Set.of("FOLLOW_GOAL", "PILOT_DECISION", "GOAL_DECISION", "FRONT_VIEW", "FRONT_SEARCH", "COURSE_APPEND",
        "CELL_CLUSTER", "CELL_CLUSTERS", "WINDOW_DONE", "SIGNAL_NEW", "SIGNAL_TOTALS", "TIMING", "SHADOW_ERA", "MAP_PROBE", "VIEW", "REGION_EVICTED",
        "TIP_FRONT", "MAP_BIT", "MAP_BRANCH_EXTENDED", "LAVA_FALL");

    private HunterDiagnosticLines() {}

    public static boolean is(String line) {
        if (!line.startsWith(PREFIX)) return false;
        int end = line.indexOf(' ', PREFIX.length());
        return TOKENS.contains(end < 0 ? line.substring(PREFIX.length()) : line.substring(PREFIX.length(), end));
    }
}
