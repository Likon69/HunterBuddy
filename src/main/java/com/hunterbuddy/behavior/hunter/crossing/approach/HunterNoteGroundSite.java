package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;

public final class HunterNoteGroundSite extends Action {
    private final HunterCheckContext check;

    public HunterNoteGroundSite(HunterCheckContext check) { super("note-ground-site"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        check.route().runtime().log("GROUND_SITE check=" + check.id() + " distanceToTarget=" + check.distanceToTarget(ctx.sensors()) + " attempt=" + check.aim().attemptNumber());
        return Success.INSTANCE;
    }
}
