package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.journal.alerts.HunterAlerts;

public final class HunterReportEnd extends Action {
    private final HunterRoute route;

    public HunterReportEnd(HunterRoute route) {
        super("report-end");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            String message = "END kind=" + route.runState().end().kind() + " reason=" + route.runState().end().reason();
            route.runtime().log(message);
            HunterAlerts.sessionEnd(route.settings(), route.runState().run(), route.runState().end());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
