package com.hunterbuddy.behavior.hunter.route.acquisition;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterFinishRun;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteEnd;

public final class HunterEndWhenNothingToAcquire extends Action {
    public static final int VERDICTS = 3;

    private final HunterRoute route;

    public HunterEndWhenNothingToAcquire(HunterRoute route) {
        super("end-when-nothing-to-acquire");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (route.session().area() != null || !route.acquisition().nothingToAcquire() || route.choice().searching()) return fail(FailureCode.NO_OPTION, "no finished empty verdict (read running, or the acquisition failed for another reason)");
        int verdicts = route.acquisition().noteNothingToAcquire();
        route.runtime().log("NOTHING_TO_ACQUIRE verdicts=" + verdicts + "/" + VERDICTS);
        if (verdicts < VERDICTS) return fail(FailureCode.NO_OPTION, "nothing to acquire " + verdicts + "/" + VERDICTS);
        HunterFinishRun.finish(route, new HunterRouteEnd(HunterRouteEnd.Kind.NOTHING_TO_ACQUIRE, "nothing to acquire after " + VERDICTS + " verdicts"));
        return Success.INSTANCE;
    }
}
