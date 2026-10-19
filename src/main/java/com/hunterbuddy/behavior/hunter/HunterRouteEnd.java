package com.hunterbuddy.behavior.hunter;

public record HunterRouteEnd(Kind kind, String reason) {
    public enum Kind { NOTHING_LEFT, NO_RESOURCES }
}
