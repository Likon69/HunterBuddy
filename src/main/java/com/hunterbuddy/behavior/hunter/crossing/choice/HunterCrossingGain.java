package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;

public final class HunterCrossingGain {
    private final HunterSettings settings;

    public HunterCrossingGain(HunterSettings settings) { this.settings = settings; }

    public double seconds() { return settings.decimal("crossing-gain-seconds"); }
}
