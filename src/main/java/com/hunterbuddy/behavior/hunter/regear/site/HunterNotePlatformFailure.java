package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNotePlatformFailure extends Action {
    private final HunterRoute route;

    public HunterNotePlatformFailure(HunterRoute route) {
        super("note-platform-failure");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.regear().recovery().notePlatformFailure();
            route.runtime().log("REGEAR_PLATFORM_FAILED count=" + route.regear().recovery().platformFailures() + "/" + HunterRegear.PLATFORM_ATTEMPTS
                + " reason=" + route.runState().failure(ctx));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
