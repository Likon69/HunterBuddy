package com.hunterbuddy.behavior.hunter;

public record HunterRouteEnd(Kind kind, String reason) {
    public enum Kind { FOUND, NO_RESOURCES, BUDGET }
}
