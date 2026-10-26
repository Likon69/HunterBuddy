package com.hunterbuddy.behavior.hunter;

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
