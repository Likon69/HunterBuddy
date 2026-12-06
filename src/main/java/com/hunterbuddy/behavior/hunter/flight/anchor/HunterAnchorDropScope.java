package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterAnchorDropScope extends Decorator {
    private final HunterDropFlight drop;

    public HunterAnchorDropScope(HunterDropFlight drop, Node child) {
        super("anchor-drop-scope", child);
        this.drop = drop;
    }

    @Override
    protected void onStart(TickContext ctx) { drop.clear(); }

    @Override
    protected NodeResult onTick(TickContext ctx) { return child().execute(ctx); }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) { drop.clear(); }
}
