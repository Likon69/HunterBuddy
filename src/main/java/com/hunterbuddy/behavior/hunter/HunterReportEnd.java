package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import meteordevelopment.meteorclient.utils.player.ChatUtils;

public final class HunterReportEnd extends Action {
    private final HunterRoute route;

    public HunterReportEnd(HunterRoute route) {
        super("report-end");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            String message = "END kind=" + route.end.kind() + " reason=" + route.end.reason();
            route.runtime.log(message);
            ChatUtils.info("%s", "HunterBot " + message);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
