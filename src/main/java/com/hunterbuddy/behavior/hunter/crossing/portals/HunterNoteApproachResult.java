package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;

final class HunterNoteApproachResult extends Action {
    private final HunterPortalApproach approach;

    HunterNoteApproachResult(HunterPortalApproach approach) {
        super("note-portal-approach-failure");
        this.approach = approach;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        Failure failure = RecordFailure.recorded(ctx, HunterReusedPortalTree.approachFailureKey());
        approach.failed(failure == null ? "unknown" : failure.code() + ":" + failure.reason());
        return Success.INSTANCE;
    }
}
