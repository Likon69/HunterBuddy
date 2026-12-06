package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;

final class HunterClimbScope extends Decorator {
    private final HunterAscentShaft shaft;

    HunterClimbScope(HunterAscentShaft shaft, Node child) {
        super("rocket-climb-scope", child);
        this.shaft = shaft;
    }

    @Override
    protected void onStart(TickContext ctx) { shaft.beginClimb(); }

    @Override
    protected NodeResult onTick(TickContext ctx) { return child().execute(ctx); }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) { shaft.endClimb(); }
}
