package com.hunterbuddy.behavior.hunter.journal.activity;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterWatchSetbacks extends Action {
    private final HunterRoute route;
    private long seen = -1;

    public HunterWatchSetbacks(HunterRoute route) {
        super("watch-server-setbacks");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            long total = ctx.sensors().setbacks();
            if (seen >= 0 && total > seen) route.runtime().log(HunterSetbackLine.of(total - seen, total, route.runState().stage(), HunterActivity.current().action(),
                ctx.sensors().movementHolder(), route.world().client().player != null && route.world().client().player.isSneaking(),
                ctx.sensors().onGround(), ctx.sensors().gliding(), ctx.sensors().regearRunning()));
            seen = total;
            return new Running("observing server position corrections");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
