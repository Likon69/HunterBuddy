package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import java.util.Locale;

public record HunterGroupRules(double headingRadians, double distanceBlocks, int minSegments, int segmentCap, int separationChunks) {
    public static HunterGroupRules of(HunterSettings settings) {
        return new HunterGroupRules(Math.toRadians(settings.decimal("group-heading-degrees")), settings.decimal("group-distance-blocks"),
            settings.integer("group-min-segments"), settings.integer("group-segment-cap"), settings.integer("group-separation-chunks"));
    }

    String describe() {
        return String.format(Locale.ROOT, "headingDegrees=%.1f distanceBlocks=%.0f minSegments=%d segmentCap=%d separationChunks=%d",
            Math.toDegrees(headingRadians), distanceBlocks, minSegments, segmentCap, separationChunks);
    }
}
