package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterExitWalkScope extends Decorator {
    private final HunterRegearPortalExit exit;

    public HunterExitWalkScope(HunterRegearPortalExit exit, Node child) {
        super("exit-walk-scope", child);
        this.exit = exit;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        return child().execute(ctx);
    }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) {
        exit.endWalk();
    }
}
