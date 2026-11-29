package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.HunterBuddyAddon;
import java.util.Locale;

final class HunterMapSlow {
    private static final double LIMIT_MS = 50;

    private HunterMapSlow() {}

    static void note(String what, long startedNanos) {
        double ms = (System.nanoTime() - startedNanos) / 1e6;
        if (ms > LIMIT_MS) HunterBuddyAddon.LOG.info("HunterBot MAP_SLOW " + what + " ms=" + String.format(Locale.ROOT, "%.1f", ms));
    }
}
