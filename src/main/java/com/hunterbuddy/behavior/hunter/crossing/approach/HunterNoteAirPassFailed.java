package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;

public final class HunterNoteAirPassFailed extends Action {
    private final HunterCheckContext check;

    public HunterNoteAirPassFailed(HunterCheckContext check) { super("note-air-pass-failed"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        check.aim().noteAirPassFailed();
        return Success.INSTANCE;
    }
}
