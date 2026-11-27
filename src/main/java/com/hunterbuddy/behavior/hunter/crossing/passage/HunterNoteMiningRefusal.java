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

final class HunterNoteMiningRefusal extends Action {
    private final HunterRoute route;
    private final HunterAscentRun run;

    HunterNoteMiningRefusal(HunterRoute route, HunterAscentRun run) {
        super("note-mining-refusal");
        this.route = route;
        this.run = run;
    }

    static boolean onlyOutOfReach(FailureCode code) { return code == FailureCode.UNREACHABLE; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        Failure recorded = RecordFailure.recorded(ctx, HunterRunState.failureKey());
        route.runtime().log("ROCKET_ASCENT stage=mining-refused reason=" + (recorded == null ? "unknown" : recorded.code() + ": " + recorded.reason()));
        if (recorded != null && onlyOutOfReach(recorded.code())) return Success.INSTANCE;
        run.refuse(run.target());
        if (run.target() != null) return Success.INSTANCE;
        run.noteMiningFailed();
        return fail(FailureCode.NO_OPTION, "mining-above-failed");
    }
}
