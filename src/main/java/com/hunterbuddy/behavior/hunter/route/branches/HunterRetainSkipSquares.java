package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.lead.HunterPassageLink;

public final class HunterRetainSkipSquares extends Action {
    private final HunterRoute route;
    private long since;
    private long lastTick = -20;

    public HunterRetainSkipSquares(HunterRoute route) {
        super("retain-skip-squares");
        this.route = route;
        since = route.player().epochMs();
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (ctx.tick() - lastTick >= 20) {
                route.skipMemory().retain(since);
                HunterPassageLink.refresh(route);
                since = route.player().epochMs();
                lastTick = ctx.tick();
            }
            return new Running("observing portal squares and stop points while following");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
