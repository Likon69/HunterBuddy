package com.hunterbuddy.behavior.hunter.route.acquisition;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterAwaitPlayerLeft extends Action {
    public HunterAwaitPlayerLeft() {
        super("await-nearby-player-cooldown");
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) { return new Running("crossing postponed while a player was seen nearby"); }
}
