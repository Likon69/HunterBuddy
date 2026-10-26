package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterAdvanceUnseenTrail extends Action {
    private static final int MAX_BRANCH_SEED_WAIT_TICKS = 200;
    private final HunterRoute route;
    private int branchSeedWaitTicks;

    public HunterAdvanceUnseenTrail(HunterRoute route) {
        super("advance-unseen-trail");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected void onActionStart(TickContext ctx) { route.movement.reset(); branchSeedWaitTicks = 0; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var trail = route.modernTrail;
            if (trail.probesConfirmed(route)) {
                route.endBranch("loaded-after-advance", true, HunterEndPlace.LOST, ctx);
                return Success.INSTANCE;
            }
            if (route.visibleContinuation()) { trail.noteVisibleFollow(); return Success.INSTANCE; }
            if (trail.view() == null || trail.view().branchId() == null) {
                if (++branchSeedWaitTicks >= MAX_BRANCH_SEED_WAIT_TICKS) return Success.INSTANCE;
                return new Running("waiting for a seeded trail branch");
            }
            var destination = trail.advanceUnseen(ctx.sensors(), route.lastKnown, route.runtime::log);
            route.movement.reached(destination, HunterMoveKind.UNSEEN);
            if (trail.unseenAdvanceLimit(ctx.sensors())) {
                if (!trail.view().trailAhead()) { trail.refresh(); route.observeVisibleTrail(ctx); }
                if (route.visibleContinuation()) { trail.noteVisibleFollow(); return Success.INSTANCE; }
                if (trail.canDeferUnseen(ctx.sensors())) { route.deferUnseenEnd(ctx); return Success.INSTANCE; }
            }
            route.checkRejectedFlight(destination);
            if (trail.unseenAdvanceExpired()) return expired(trail, destination, ctx.sensors());
            route.heading = trail.unseenHeading();
            route.aim(destination, ctx);
            route.noteTrailEnd(HunterEndCause.CONTINUES);
            return new Running("advancing within the unseen trail allowance");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private NodeResult expired(HunterModernTrail trail, BlockPos destination, Sensors sensors) {
        if (trail.restartAdvance()) {
            route.movement.missed();
            return new Running("restarting the advance that ran out of time");
        }
        if (!sensors.gliding()) throw HunterPathReason.UNREACHABLE.failure();
        route.noteBlockedFlight(destination, HunterPathReason.UNREACHABLE);
        return new Running("the advance target is a blocked flight, the flight guard handles it");
    }
}
