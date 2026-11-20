package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRegistry;
import com.hunterbuddy.behavior.hunter.map.screen.HunterDisplay;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRouteRegions;
import com.hunterbuddy.behavior.hunter.perception.found.HunterFoundWatch;

public interface HunterRouteRuntime {
    void log(String message);
    void trace(String message);
    HunterRouteRegions regions();
    HunterWorldSession world();
    HunterCheckRegistry checks();
    HunterFoundWatch found();
    HunterDisplay display();
    default long nearbyPlayerMillisLeft(long now) { return 0; }
    default void prioritizeTrailEnd(long tip) {}
    void tick(long tick);
    String status();
}
