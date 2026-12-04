package com.hunterbuddy.behavior.hunter.route.lead;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineDetour;

public final class HunterLeadLevel {
    private HunterLeadLevel() {}

    public static boolean due(HunterRoute route) {
        HunterLineDetour detour = route.lineRun().detour();
        return detour.levelFinished(id -> HunterLeadCrossFinished.of(route, id));
    }

    public static boolean stackLost(HunterRoute route) {
        HunterLineDetour detour = route.lineRun().detour();
        return !route.crossingRun().skipSelected() && detour.stackBroken(id -> !HunterLeadCrossFinished.of(route, id));
    }
}
