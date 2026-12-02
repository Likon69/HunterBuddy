package com.hunterbuddy.behavior.hunter.route.lead;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterLeadCrossFinished {
    private HunterLeadCrossFinished() {}

    public static boolean of(HunterRoute route, String crossingId) {
        return !route.crossingRun().skipSelected() && route.passageZones().crossingsStream().noneMatch(crossing -> crossing.id().equals(crossingId));
    }

    public static boolean lineToResume(HunterRoute route) {
        return route.lineRun().detour().lineToResume(id -> of(route, id));
    }

    public static boolean ofDetour(HunterRoute route) {
        return route.lineRun().detour().resumable(id -> of(route, id));
    }
}
