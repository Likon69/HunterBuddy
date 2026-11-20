package com.hunterbuddy.behavior.nodes.timing;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class Delay extends Node {
    private final int ticks;
    private int elapsed;

    public Delay(int ticks) {
        super("delay(" + ticks + ")");
        if (ticks < 0) throw new IllegalArgumentException("negative delay");
        this.ticks = ticks;
    }

    @Override
    protected void onStart(TickContext ctx) {
        elapsed = 0;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        return elapsed++ >= ticks ? Success.INSTANCE : new Running("waiting");
    }
}
