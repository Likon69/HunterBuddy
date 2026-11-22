package com.hunterbuddy.behavior.hunter.flight.takeoff;

public enum HunterTakeoffMode {
    WATER, IN_PLACE, BARITONE;

    public String label() { return name().toLowerCase().replace('_', '-'); }
}
