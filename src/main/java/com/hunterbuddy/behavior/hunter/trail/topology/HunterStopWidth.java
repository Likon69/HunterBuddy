package com.hunterbuddy.behavior.hunter.trail.topology;

import java.util.Locale;

public record HunterStopWidth(double widest, double base, double factor) {
    public String describe() {
        return String.format(Locale.ROOT, "STOP_WIDTH width=%.1f base=%.1f factor=%.2f", widest, base, factor);
    }
}
