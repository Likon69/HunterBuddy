package com.hunterbuddy.behavior.hunter.flight.following;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterRestartGlideClock extends Action {
    private final HunterGlideClock clock;

    public HunterRestartGlideClock(HunterGlideClock clock) {
        super("restart-glide-clock");
        this.clock = clock;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        clock.restart();
        return Success.INSTANCE;
    }
}
