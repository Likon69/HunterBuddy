package com.hunterbuddy.behavior.hunter.journal.alerts;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterNoteStageRecovery extends Decorator {
    private final String stage;
    private String tag;

    public HunterNoteStageRecovery(String stage, Node branch) {
        super("note-recovery(" + stage + ")", branch);
        this.stage = stage;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (result instanceof Success) HunterAlerts.stageRecovered(tag());
        return result;
    }

    private String tag() {
        if (tag == null) tag = HunterStageId.tag(HunterStageId.ofRecovery(this, stage));
        return tag;
    }
}
