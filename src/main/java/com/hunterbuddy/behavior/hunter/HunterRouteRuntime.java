package com.hunterbuddy.behavior.hunter;

public interface HunterRouteRuntime {
    void log(String message);
    void trace(String message);
    HunterRouteRegions regions();
    HunterWorldSession world();
    HunterCheckRegistry checks();
    HunterFoundWatch found();
    HunterDisplay display();
    void tick(long tick);
    String status();
}
