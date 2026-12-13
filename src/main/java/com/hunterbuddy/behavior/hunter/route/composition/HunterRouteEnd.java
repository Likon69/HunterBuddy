package com.hunterbuddy.behavior.hunter.route.composition;

public record HunterRouteEnd(Kind kind, String reason) {
    public enum Kind { FOUND, NO_RESOURCES, BUDGET, RESUMED, RETURN_IMPOSSIBLE, NOTHING_TO_ACQUIRE,
        AREA_COMPLETE, AREA_PARTIAL, AREA_CANCELLED }

    public boolean endsArea() {
        return kind == Kind.AREA_COMPLETE || kind == Kind.AREA_PARTIAL || kind == Kind.AREA_CANCELLED;
    }
}
