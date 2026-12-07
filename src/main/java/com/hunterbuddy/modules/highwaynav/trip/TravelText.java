package com.hunterbuddy.modules.highwaynav.trip;

import java.util.Locale;

final class TravelText {
    private static final double BLOCKS_PER_KILOMETRE = 1000.0;
    private static final int SECONDS_PER_MINUTE = 60;
    private static final int SECONDS_PER_HOUR = 3600;

    private TravelText() {}

    static String distance(double blocks) {
        return blocks >= BLOCKS_PER_KILOMETRE ? kilometres(blocks) : String.format(Locale.ROOT, "%.0f m", blocks);
    }

    static String kilometres(double blocks) {
        return String.format(Locale.ROOT, "%.1f km", blocks / BLOCKS_PER_KILOMETRE);
    }

    static String duration(long seconds) {
        if (seconds >= SECONDS_PER_HOUR) return String.format(Locale.ROOT, "%dh %02dm", seconds / SECONDS_PER_HOUR, seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE);
        if (seconds >= SECONDS_PER_MINUTE) return String.format(Locale.ROOT, "%dm %02ds", seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE);
        return seconds + "s";
    }
}
