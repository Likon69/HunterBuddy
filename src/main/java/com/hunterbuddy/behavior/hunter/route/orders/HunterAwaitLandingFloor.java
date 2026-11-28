package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterAwaitLandingFloor extends Action {
    private final HunterLandingSite site;

    public HunterAwaitLandingFloor(HunterLandingSite site) {
        super("await-landing-floor");
        this.site = site;
        limit(Integer.MAX_VALUE);
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        return site.searching() ? new Running("looking for a dry floor near the point") : Success.INSTANCE;
    }
}
