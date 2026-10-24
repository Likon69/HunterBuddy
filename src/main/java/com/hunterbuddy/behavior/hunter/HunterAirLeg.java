package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import java.util.function.Predicate;

final class HunterAirLeg {
    private final HunterAirApproach approach;
    private final HunterWatchAirFlight watch;
    private final Predicate<Sensors> cutReady;

    HunterAirLeg(HunterAirApproach approach, HunterWatchAirFlight watch, Predicate<Sensors> cutReady) {
        this.approach = approach;
        this.watch = watch;
        this.cutReady = cutReady;
    }

    HunterAirApproach approach() { return approach; }

    HunterWatchAirFlight watch() { return watch; }

    boolean passedWithoutCut(Sensors sensors) { return !cutReady.test(sensors) && approach.missedCut(sensors, watch); }

    boolean flying(Sensors sensors) { return !approach.missedCut(sensors, watch); }
}
