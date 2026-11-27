package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;

final class HunterNoteSurfaceStop extends Action {
    private final HunterRoute route;
    private String lastReason = "";
    private boolean stuckNoted;

    HunterNoteSurfaceStop(HunterRoute route) {
        super("note-surface-exit-stopped");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        String reason = String.valueOf(route.runState().failure(ctx));
        Failure recorded = RecordFailure.recorded(ctx, HunterRunState.failureKey());
        if (!stuckNoted && recorded != null && recorded.code() == FailureCode.LOOP) {
            stuckNoted = true;
            route.runtime().log("ROCKET_ASCENT stage=stuck reason=no-progress-after-5-starts");
        }
        if (reason.equals(lastReason)) return Success.INSTANCE;
        lastReason = reason;
        route.runtime().log("SURFACE_EXIT_STOPPED underground=true reason=" + reason + " the bot stays put and tries again every second");
        return Success.INSTANCE;
    }
}
