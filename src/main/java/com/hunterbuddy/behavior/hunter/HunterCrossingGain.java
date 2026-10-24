package com.hunterbuddy.behavior.hunter;

public final class HunterCrossingGain {
    private final HunterSettings settings;

    public HunterCrossingGain(HunterSettings settings) { this.settings = settings; }

    public double seconds() { return settings.decimal("crossing-gain-seconds"); }
}
