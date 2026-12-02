package com.hunterbuddy.behavior.hunter.map.controls;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterTally;
import java.util.List;
import java.util.Locale;

public final class HunterMapSessionText {
    private static final int BLOCKS_PER_THOUSAND = 1_000;

    public static String compact(HunterTally.Report report) {
        if (!report.started()) return "No session";
        String distance = report.distanceBlocks() < BLOCKS_PER_THOUSAND ? Long.toString(report.distanceBlocks())
            : String.format(Locale.ROOT, "%.1fk", report.distanceBlocks() / (double) BLOCKS_PER_THOUSAND);
        return report.minutes() + "m · " + distance + " blocks";
    }

    public static List<String> variants(HunterTally.Report report) {
        if (!report.started()) return List.of("No session");
        String compact = compact(report);
        return List.of("Session " + compact.replace(" blocks", " blocks flown"), compact.replace(" blocks", " blocks flown"), compact, report.minutes() + "m");
    }

    public static String details(HunterTally.Report report) {
        if (!report.started()) return "No session";
        return "Session: " + report.minutes() + "m, " + report.distanceBlocks() + " blocks, " + report.newTrailChunks() + " new chunks, "
            + report.crossings() + " crossings, " + report.regears() + " regears, " + report.turnBacks() + " turn-backs";
    }

    private HunterMapSessionText() {}
}
