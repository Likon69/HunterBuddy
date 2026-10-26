package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterAdvanceUnseenTrail extends Action {
    static final int ADVANCE_TICKS = 600;
    private final HunterRoute route;

    public HunterAdvanceUnseenTrail(HunterRoute route) {
        super("advance-unseen-trail");
        this.route = route;
        limit(ADVANCE_TICKS);
    }

    @Override
    protected void onActionStart(TickContext ctx) { route.movement.reset(); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var trail = route.modernTrail;
            if (trail.probesConfirmed(route)) {
                route.endBranch("loaded-after-advance", true, HunterEndPlace.LOST, ctx);
                return Success.INSTANCE;
            }
            var destination = trail.advanceUnseen(ctx.sensors(), route.lastKnown, ctx.tick(), route.runtime::log);
            if (route.movement.reached(destination, HunterMoveKind.UNSEEN) || trail.unseenAdvanceLimit(ctx.sensors()) || trail.unseenAdvanceExpired(ctx.tick())) {
                if (trail.unseenAdvanceExpired(ctx.tick())) route.movement.missed();
                route.deferUnseenEnd(ctx);
                return Success.INSTANCE;
            }
            route.heading = trail.unseenHeading();
            route.aim(destination, ctx);
            route.noteTrailEnd(HunterEndCause.CONTINUES);
            return new Running("advancing within the unseen trail allowance");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
