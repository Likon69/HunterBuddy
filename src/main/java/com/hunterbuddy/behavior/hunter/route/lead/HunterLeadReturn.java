package com.hunterbuddy.behavior.hunter.route.lead;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineDetour;

public final class HunterLeadReturn {
    private HunterLeadReturn() {}

    private static HunterCrossing crossing(HunterRoute route) {
        HunterLineDetour detour = route.lineRun().detour();
        if (!detour.held() || detour.crossingId() == null || !detour.otherDimension() || route.crossingRun().skipSelected()) return null;
        HunterCrossing open = route.passageZones().openCrossing();
        return open != null && open.id().equals(detour.crossingId()) ? open : null;
    }

    public static boolean due(HunterRoute route) {
        HunterCrossing open = crossing(route);
        var hold = route.crossingRun().crossingHold();
        return open != null && route.lineRun().detour().isOver() && !open.returnsExhausted() && !hold.held() && !hold.crossingRefused();
    }

    public static String exhaustedReason(HunterRoute route) {
        HunterCrossing open = crossing(route);
        if (open == null || !route.lineRun().detour().isOver()) return null;
        if (open.returnsExhausted()) return "returns-failed";
        return route.crossingRun().crossingHold().crossingRefused() ? "return-refused" : null;
    }
}
