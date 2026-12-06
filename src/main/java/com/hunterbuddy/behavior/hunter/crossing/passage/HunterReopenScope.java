package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;

final class HunterReopenScope extends Decorator {
    private final HunterAscentShaft shaft;

    HunterReopenScope(HunterAscentShaft shaft, Node child) {
        super("glide-reopen-scope", child);
        this.shaft = shaft;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) { return child().execute(ctx); }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) { shaft.noteReopenEnd(reason == ExitReason.FAILED); }
}
