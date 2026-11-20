package com.hunterbuddy.behavior.farmer.mining;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class ResumeMineWork extends Node {
    public ResumeMineWork() {
        super("resume-mining-after-oxygen-recovery");
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        return new Running("oxygen recovered; resume the interrupted mining node");
    }
}
