package com.hunterbuddy.behavior.hunter.route.lead;

import com.hunterbuddy.behavior.hunter.crossing.choice.HunterLeadCandidate;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineDetour;

public final class HunterLeadCrossGuard {
    private HunterLeadCrossGuard() {}

    public static boolean due(HunterRoute route) {
        HunterLineDetour detour = route.lineRun().detour();
        if (!detour.held() || route.crossingRun().skipSelected()) return false;
        if (detour.crossingId() != null && !(detour.crossed() && detour.depth() < HunterLineDetour.MAX_DEPTH)) return false;
        if (detour.trailEnd() == null) return detour.offeredPassage() != null;
        return HunterLeadCandidate.of(route).decide(detour.trailEnd()).allowedNow();
    }
}
