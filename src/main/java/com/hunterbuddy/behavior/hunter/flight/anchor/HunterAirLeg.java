package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import java.util.function.Predicate;

public final class HunterAirLeg {
    private final HunterAirApproach approach;
    private final HunterWatchAirFlight watch;
    private final Predicate<Sensors> cutReady;

    public HunterAirLeg(HunterAirApproach approach, HunterWatchAirFlight watch, Predicate<Sensors> cutReady) {
        this.approach = approach;
        this.watch = watch;
        this.cutReady = cutReady;
    }

    public HunterAirApproach approach() { return approach; }

    public HunterWatchAirFlight watch() { return watch; }

    public boolean passedWithoutCut(Sensors sensors) { return !cutReady.test(sensors) && approach.missedCut(sensors, watch); }

    public boolean flying(Sensors sensors) { return !approach.missedCut(sensors, watch); }
}
