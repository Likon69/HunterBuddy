package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.resource.Resource;

public final class HunterAwaitBaritoneRelease extends Action {
    static final int LEASE_WAIT_TICKS = 100;
    private int waited;

    public HunterAwaitBaritoneRelease() { super("await-baritone-release"); }

    @Override
    protected void onActionStart(TickContext ctx) { waited = 0; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (ctx.leases().holder(Resource.BARITONE).isEmpty() || ++waited >= LEASE_WAIT_TICKS) return Success.INSTANCE;
        return new Running("waiting for Baritone to release the movement before building on the ground");
    }
}
