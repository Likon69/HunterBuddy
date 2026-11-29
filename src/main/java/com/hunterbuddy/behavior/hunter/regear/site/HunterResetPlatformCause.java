package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegearRecovery;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

final class HunterResetPlatformCause extends Action {
    private final HunterRoute route;

    HunterResetPlatformCause(HunterRoute route) {
        super("reset-platform-cause");
        this.route = route;
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        route.regear().recovery().notePlatformCause(HunterRegearRecovery.PlatformCause.NONE);
        return Success.INSTANCE;
    }
}
