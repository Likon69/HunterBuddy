package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;

public final class HunterNotePortalOut extends Action {
    private final HunterCheckContext check;

    public HunterNotePortalOut(HunterCheckContext check) { super("note-portal-out-while-armed"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        check.route().runtime().log("PORTAL_OUT_WHILE_ARMED check=" + check.id() + " frameIntact=" + check.frameInWorld());
        return Success.INSTANCE;
    }
}
