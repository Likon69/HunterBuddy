package com.hunterbuddy.behavior.hunter.route.composition;

public record HunterRouteEnd(Kind kind, String reason) {
    public enum Kind { FOUND, NO_RESOURCES, BUDGET, RESUMED, RETURN_IMPOSSIBLE, NOTHING_TO_ACQUIRE }
}
