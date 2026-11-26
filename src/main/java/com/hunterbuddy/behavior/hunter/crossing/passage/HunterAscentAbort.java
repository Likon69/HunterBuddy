package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;

final class HunterAscentAbort extends Action {
    private final HunterRoute route;
    private final HunterAscentRun run;

    HunterAscentAbort(HunterRoute route, HunterAscentRun run) {
        super("rocket-ascent-abort");
        this.route = route;
        this.run = run;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        Failure recorded = RecordFailure.recorded(ctx, HunterRunState.failureKey());
        boolean grounded = ctx.sensors().onGround();
        String reason = run.reason().isEmpty() ? recorded == null ? "unknown" : recorded.reason() : run.reason();
        run.note("abort", route.world().feet().getY(), "caught=" + grounded + " reason=" + reason);
        return fail(FailureCode.NO_OPTION, reason);
    }
}
