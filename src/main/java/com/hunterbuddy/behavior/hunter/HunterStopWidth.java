package com.hunterbuddy.behavior.hunter;

import java.util.Locale;

record HunterStopWidth(double widest, double base, double factor) {
    String describe() {
        return String.format(Locale.ROOT, "STOP_WIDTH width=%.1f base=%.1f factor=%.2f", widest, base, factor);
    }
}
