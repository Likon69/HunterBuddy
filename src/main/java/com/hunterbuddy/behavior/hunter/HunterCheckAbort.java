package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterCheckAbort extends Node {
    private final HunterCheckContext check;

    public HunterCheckAbort(HunterCheckContext check) { super("hunter-check-abort"); this.check = check; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        check.route.passage.clear();
        if (!check.placed.isEmpty() && !check.flags.contains("FRAME_RECOVERED")) check.flags.add("SOURCE_FRAME_REMAINS");
        check.route.runtime.log("PORTAL_ABORT_PERSIST check=" + check.id + " reason=" + check.detail + " flags=" + check.flags);
        return Success.INSTANCE;
    }
}
