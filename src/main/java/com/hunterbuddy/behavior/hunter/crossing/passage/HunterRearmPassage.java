package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;

public final class HunterRearmPassage extends Action {
    private final HunterCheckContext check;

    public HunterRearmPassage(HunterCheckContext check) { super("rearm-passage-after-relight"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        check.route().passage().clear();
        check.route().runtime().log("PORTAL_RELIT check=" + check.id());
        return Success.INSTANCE;
    }
}
