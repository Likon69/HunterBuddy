package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegearRecovery;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterRefuseFlyOnLanding extends Action {
    private final HunterRoute route;

    public HunterRefuseFlyOnLanding(HunterRoute route) {
        super("refuse-landing-after-fly-on");
        this.route = route;
    }

    static boolean flyOn(HunterRegearRecovery.PlatformCause cause) { return cause == HunterRegearRecovery.PlatformCause.FLY_ON; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (!route.regear().recovery().refuseFlyOnLanding()) return Success.INSTANCE;
        route.runtime().log("REGEAR_FLY_ON reason=" + route.runState().failure(ctx) + " action=keep-flying-the-line regear-retries-later");
        return fail(FailureCode.NO_OPTION, "no safe air column on the line: the flight goes on and the regear retries later");
    }
}
