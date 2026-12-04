package com.hunterbuddy.behavior.hunter.route.lead;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterLeadDeath {
    private HunterLeadDeath() {}

    public static void release(HunterRoute route) {
        if (route.lineRun().detour().held()) route.lineRun().detour().lose("stack-lost");
    }
}
