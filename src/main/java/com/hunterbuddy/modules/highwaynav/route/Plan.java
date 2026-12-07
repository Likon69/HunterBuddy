package com.hunterbuddy.modules.highwaynav.route;

public record Plan(Route route, String refusal, double goalOffset) {
    static Plan of(Route route, double goalOffset) { return new Plan(route, null, goalOffset); }

    static Plan refused(String reason) { return new Plan(null, reason, 0); }
}
