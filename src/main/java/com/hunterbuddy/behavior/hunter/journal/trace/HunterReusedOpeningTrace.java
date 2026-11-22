package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.recovery.RestartPolicy;

public final class HunterReusedOpeningTrace extends Action {
    private final HunterCheckContext check;

    private HunterReusedOpeningTrace(HunterCheckContext check) {
        super("observe-reused-opening-contact");
        this.check = check;
        limit(Integer.MAX_VALUE);
    }

    public static Node around(HunterCheckContext check, Node main) {
        return new Parallel("with-opening-contact-trace", ParallelPolicy.MAIN, RestartPolicy.ONCE, main, new HunterReusedOpeningTrace(check));
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        check.reused().observe(check.insideReusedPortal(), check.route().runState().clockTick(), check.id(), check.route().runtime()::log);
        return new Running("observing opening contact");
    }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) {
        check.reused().leave(check.route().runState().clockTick(), check.id(), check.route().runtime()::log);
    }
}
