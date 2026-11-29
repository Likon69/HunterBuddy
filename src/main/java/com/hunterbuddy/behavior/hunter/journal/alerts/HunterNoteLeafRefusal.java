package com.hunterbuddy.behavior.hunter.journal.alerts;

import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterNoteLeafRefusal extends Decorator {
    static final String NAME_PREFIX = "note-leaf-refusal(";
    private final String stage;
    private String tag;

    public HunterNoteLeafRefusal(String stage, Node leaf) {
        super(NAME_PREFIX + stage + ")", leaf);
        this.stage = stage;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (result instanceof Failure failure && failure.code() == FailureCode.LOOP) HunterAlerts.budgetRefused(stage, tag());
        return result;
    }

    private String tag() {
        if (tag == null) tag = HunterStageId.tag(HunterStageId.ofRefusal(this, stage));
        return tag;
    }
}
