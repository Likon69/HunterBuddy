package com.hunterbuddy.behavior.hunter.route.lead;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineDetour;

public final class HunterLeadOutcome {
    private HunterLeadOutcome() {}

    public static String unresolvedReason(HunterRoute route) {
        if (route.lineRun().detour().crossingId() == null) return null;
        if (route.lineRun().detour().otherDimension()) return route.crossingRun().crossingHold().returnFailedFor(route.lineRun().detour().crossingId()) ? "returns-failed" : "crossing-closed";
        if (route.crossingRun().crossingHold().held()) return "deferred";
        String reason = route.lineRun().detour().resumeReason();
        return HunterLineDetour.CROSSING_RETURNED.equals(reason) ? null : reason;
    }
}
