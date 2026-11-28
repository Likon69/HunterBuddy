package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.hunter.flight.following.HunterPathBlockage;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRegistry;
import com.hunterbuddy.behavior.hunter.map.screen.HunterDisplay;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRouteRegions;
import com.hunterbuddy.behavior.hunter.perception.found.HunterFoundWatch;

public interface HunterRouteRuntime {
    void log(String message);
    void trace(String message);
    HunterRouteRegions regions();
    com.hunterbuddy.behavior.hunter.perception.signals.HunterLavaColumns lavaColumns();
    HunterWorldSession world();
    HunterCheckRegistry checks();
    HunterFoundWatch found();
    HunterDisplay display();
    HunterPathBlockage blockage();
    default long nearbyPlayerMillisLeft(long now) { return 0; }
    default void prioritizeTrailEnd(long tip) {}
    void tick(long tick);
    String status();
}
